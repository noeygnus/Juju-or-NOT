package com.nhyh.joojoo.stock.engine;

import com.nhyh.joojoo.global.game.CursorPosition;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.game.ReplayCursor;
import com.nhyh.joojoo.stock.messaging.StockPriceBroadcaster;
import com.nhyh.joojoo.stock.messaging.StockRankingBroadcaster;
import com.nhyh.joojoo.stock.metrics.PriceTickMetrics;
import com.nhyh.joojoo.stock.entity.DailyPrice;
import com.nhyh.joojoo.stock.entity.StockPrice;
import com.nhyh.joojoo.stock.impact.PriceImpactState;
import com.nhyh.joojoo.stock.repository.DailyPriceRepository;
import com.nhyh.joojoo.stock.repository.StockPriceRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 시세 엔진. 매 초 게임 시각 기준으로 종목별 base 시세를 생성해 진행 중 1분봉에 반영하고,
 * 분이 완성되면 stock_prices에 저장한다. game.engine.enabled=true 일 때만 동작(단일 인스턴스 전제).
 *
 * <p><b>가격 임팩트</b>: base 시세(과거 궤적 + 노이즈, [저,고] clamp)에 체결 순매수량으로 만든 임팩트를 곱한 값이
 * 최종 시세다. 이 한 곳에서 적용하므로 1분봉 저장·실시간 방송·체결가 조회(GameQuoteService)가 모두 같은 가격을 본다.
 * 노이즈 상태는 base 기준으로 이어 가, 임팩트가 과거 궤적 생성 자체를 흔들지 않게 한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "game.engine", name = "enabled", havingValue = "true")
public class PriceEngine {

    private static final int SECONDS_PER_MINUTE = 60;
    private static final int RANKING_TOP_N = 5;   // 메인 화면 거래량 TOP 5 고정

    private final DailyPriceRepository dailyPriceRepository;
    private final StockPriceRepository stockPriceRepository;
    private final ReplayCursor replayCursor;
    private final BasePriceGenerator priceGenerator;
    private final VolumeSplitter volumeSplitter;
    private final EngineState engineState;
    private final GameClock gameClock;
    private final StockPriceBroadcaster broadcaster;
    private final StockRankingBroadcaster rankingBroadcaster;
    private final EngineLeadership leadership;
    private final PriceTickMetrics tickMetrics;
    private final PriceImpactState priceImpactState;

    private final Random random = new Random();

    private Map<Long, List<Ohlcv>> barsByStock = Map.of();
    private int barCount = 0;

    // 현재 재생 중인 봉의 종목별 15분 거래량 분배 캐시 (스케줄러 단일 스레드에서만 접근)
    private final Map<Long, long[]> minuteVolumes = new HashMap<>();
    private int cachedBarIndex = -1;

    @PostConstruct
    void loadBars() {
        Map<Long, List<Ohlcv>> map = new LinkedHashMap<>();
        for (DailyPrice dp : dailyPriceRepository.findAllByOrderByStock_IdAscTradeDateAsc()) {
            map.computeIfAbsent(dp.getStock().getId(), k -> new ArrayList<>())
                    .add(new Ohlcv(dp.getOpenPrice(), dp.getHighPrice(), dp.getLowPrice(),
                            dp.getClosePrice(), dp.getVolume()));
        }
        map.replaceAll((stockId, bars) -> backAdjust(bars));
        this.barsByStock = map;
        this.barCount = map.values().stream().mapToInt(List::size).min().orElse(0);
        log.info("[ENGINE] 일봉 로드: {}종목, 봉 {}개", map.size(), barCount);
    }

    /**
     * 오버나이트 갭을 제거해 봉을 연속으로 이어붙인다(비율 back-adjust).
     * 봉 i의 O/H/L/C에 누적 factor를 곱해 조정 시가(i) = 조정 종가(i-1)이 되게 한다.
     * factor는 원본 종가(i-1)/시가(i)의 누적곱이라 일중 등락률(%)은 보존되고, 15분 봉 경계 점프만 사라진다.
     * 거래량은 조정하지 않는다. (표시 가격은 KRX 절대가와 달라지지만 등락·모양은 동일)
     */
    static List<Ohlcv> backAdjust(List<Ohlcv> raw) {
        List<Ohlcv> adjusted = new ArrayList<>(raw.size());
        double factor = 1.0;
        for (int i = 0; i < raw.size(); i++) {
            Ohlcv b = raw.get(i);
            if (i > 0) {
                long prevClose = raw.get(i - 1).close();
                long open = b.open();
                if (open > 0) {
                    factor *= (double) prevClose / open;
                }
            }
            adjusted.add(new Ohlcv(
                    Math.round(b.open() * factor),
                    Math.round(b.high() * factor),
                    Math.round(b.low() * factor),
                    Math.round(b.close() * factor),
                    b.volume()));
        }
        return adjusted;
    }

    @Scheduled(fixedDelay = 1000)
    void tick() {
        if (!leadership.isLeader()) {
            tickMetrics.reset();
            return;   // 리더가 아니면 발행/저장하지 않는다(다중 인스턴스 이중 발행 방지). loadBars는 승계 대비 유지.
        }
        if (barCount == 0 || !gameClock.isOpen()) {
            tickMetrics.reset();
            return;
        }
        // 실제로 시세를 만드는 틱만 간격을 잰다(건너뛴 구간은 reset 으로 제외). 스케줄러 스레드 경합 계측용.
        tickMetrics.recordTickStart(System.nanoTime());
        CursorPosition pos = replayCursor.position(barCount);
        refreshVolumeCache(pos.barIndex());

        Instant minuteStart = gameClock.currentMinuteStart().toInstant();
        int totalSec = (int) (pos.progress() * ReplayCursor.SECONDS_PER_BAR); // 0~899
        int minuteInBar = totalSec / SECONDS_PER_MINUTE;         // 0~14
        int secInMinute = totalSec % SECONDS_PER_MINUTE;         // 0~59

        barsByStock.forEach((stockId, bars) -> {
            Ohlcv bar = bars.get(pos.barIndex());
            double prevNoise = engineState.noise(stockId);
            PriceTick tick = priceGenerator.next(bar, pos.progress(), prevNoise, random.nextGaussian());
            engineState.setNoise(stockId, tick.noise());
            // base 시세에 이번 틱까지 쌓인 체결 순매수량의 임팩트를 곱한다(최대 ±5%라 과거 [저,고]를 조금 넘을 수 있음).
            long price = priceImpactState.applyTick(stockId, tick.price());

            long volumeDelta = volumeDelta(stockId, minuteInBar, secInMinute);
            engineState.recordTick(stockId, minuteStart, price, volumeDelta)
                    .ifPresent(this::save);

            // 이번 틱 시세를 공유 토픽으로 브로드캐스트(등락률·당일 누적 거래량은 broadcaster가 계산).
            // 발행은 부가 기능이므로, 실패해도 이 종목만 건너뛰고 나머지 종목의 시세 생성·저장은 계속한다.
            // (주문 체결의 OrderSettlementConsumer 가 결과 push 실패를 격리하는 것과 동일한 원칙.)
            try {
                broadcaster.broadcast(stockId, price, volumeDelta);
            } catch (Exception e) {
                log.warn("[ENGINE] 시세 브로드캐스트 실패(무시하고 계속): stock={}", stockId, e);
            }
        });

        // 전 종목 시세 갱신 후 이번 틱의 거래량 TOP N을 1회 발행한다(부가 기능이라 실패해도 엔진은 계속).
        try {
            rankingBroadcaster.broadcast(RANKING_TOP_N);
        } catch (Exception e) {
            log.warn("[ENGINE] 거래량 랭킹 브로드캐스트 실패(무시하고 계속)", e);
        }
    }

    /** 봉이 바뀌면 종목별 15분 거래량 분배를 다시 계산해 캐시한다. */
    private void refreshVolumeCache(int barIndex) {
        if (barIndex == cachedBarIndex) {
            return;
        }
        barsByStock.forEach((stockId, bars) ->
                minuteVolumes.put(stockId,
                        volumeSplitter.split(bars.get(barIndex).volume(), ReplayCursor.GAME_MINUTES_PER_BAR, random)));
        cachedBarIndex = barIndex;
    }

    /** 현재 분(target) 거래량을 60초에 걸쳐 선형 누적하도록 이 틱의 증분을 계산한다(합 ≈ target). */
    private long volumeDelta(long stockId, int minuteInBar, int secInMinute) {
        return volumeDeltaFor(minuteVolumes.get(stockId)[minuteInBar], secInMinute);
    }

    /** 분 총거래량 target을 60초에 선형 분배할 때, secInMinute(0~59) 틱의 증분(60틱 합 = target). */
    static long volumeDeltaFor(long target, int secInMinute) {
        return target * (secInMinute + 1) / SECONDS_PER_MINUTE - target * secInMinute / SECONDS_PER_MINUTE;
    }

    private void save(CompletedMinute c) {
        Ohlcv o = c.ohlcv();
        try {
            stockPriceRepository.save(StockPrice.builder()
                    .stockId(c.stockId())
                    .minuteAt(c.minuteStart())
                    .openPrice(o.open())
                    .highPrice(o.high())
                    .lowPrice(o.low())
                    .closePrice(o.close())
                    .volume(o.volume())
                    .build());
        } catch (DataIntegrityViolationException e) {
            // 재시작 등으로 이미 저장된 분봉이면 skip (PK: stock_id, minute_at)
            log.debug("[ENGINE] 중복 분봉 skip: stock={} minute={}", c.stockId(), c.minuteStart());
        }
    }
}
