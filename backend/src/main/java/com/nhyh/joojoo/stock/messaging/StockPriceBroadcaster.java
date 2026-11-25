package com.nhyh.joojoo.stock.messaging;

import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.util.Percentages;
import com.nhyh.joojoo.stock.dto.StockDetailPriceEvent;
import com.nhyh.joojoo.stock.dto.StockPriceEvent;
import com.nhyh.joojoo.stock.entity.StockPrice;
import com.nhyh.joojoo.stock.repository.DailySeed;
import com.nhyh.joojoo.stock.repository.StockPriceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 시세 엔진의 한 틱(종목·현재가·거래량 증분)을 파생값까지 채워 두 토픽으로 브로드캐스트한다.
 * <ul>
 *   <li>목록용 {@link StockPriceEvent} → 공유 토픽 {@code /topic/stocks/prices}</li>
 *   <li>상세용 {@link StockDetailPriceEvent} → 종목별 토픽 {@code /topic/stocks/{stockId}/price}
 *       (기준가 대비 변동금액·당일 고가·저가를 추가로 포함)</li>
 * </ul>
 *
 * <p>초당 전 종목이 지나가는 hot-path 라, 매 틱 DB 를 다시 읽지 않도록 종목별로 캐시한다.
 * <ul>
 *   <li>등락률 기준가(baseline): 직전 15분 경계 이전 마지막 봉의 종가(장 첫 15분·직전 봉 없음이면 전일 종가).
 *       15분마다 바뀌므로 경계가 바뀔 때 캐시를 비워 다음 종목 틱에서 1회 재조회한다(없으면 null 캐시).</li>
 *   <li>당일 누적 거래량·고가·저가: 거래일 시작/재시작 시 저장된 당일 봉으로 1회 seed 한 뒤,
 *       거래량은 엔진이 주는 증분을 더하고, 고가·저가는 매 틱 현재가로 갱신한다.</li>
 * </ul>
 * 거래일이 바뀌면 당일 집계 캐시를, 15분 경계가 바뀌면 기준가 캐시를 각각 비워 다음 종목 틱에서 다시 seed 한다.
 *
 * <p>기준가 경계 순간(예: 09:30:00 틱)에도 엔진은 종목별로 직전 분봉을 먼저 저장한 뒤 broadcast 하므로
 * (PriceEngine 참고), 경계 이전 마지막 봉 재조회가 방금 완성된 봉을 정확히 집어 REST 정의와 일치한다.
 *
 * <p>엔진 스케줄러(단일 스레드)에서만 호출되므로 캐시는 동기화 없는 일반 Map 을 쓴다.
 */
@Component
@RequiredArgsConstructor
public class StockPriceBroadcaster {

    private final StockPriceRepository stockPriceRepository;
    private final StockPricePublisher publisher;
    private final GameClock gameClock;

    private final Map<Long, Long> dailyVolumeByStock = new HashMap<>();
    private final Map<Long, Long> dailyHighByStock = new HashMap<>();  // null = 오늘 봉 없음(첫 틱에 현재가로 시작)
    private final Map<Long, Long> dailyLowByStock = new HashMap<>();
    private final Map<Long, Long> baselineByStock = new HashMap<>();  // 직전 15분 경계 종가, null = 기준 봉 없음
    private final Map<Long, StockPriceEvent> latestByStock = new HashMap<>();  // 종목별 최신 목록용 이벤트(거래량 랭킹 재사용)
    private LocalDate cachedTradingDay;
    private Instant cachedBaselineMark;  // 현재 캐시된 15분 기준 경계

    /**
     * 한 종목의 이번 틱 시세를 목록·상세 두 토픽으로 브로드캐스트한다.
     *
     * @param stockId      종목 ID
     * @param currentPrice 이번 틱 체결가
     * @param volumeDelta  이번 틱에 발생한 거래량 증분(엔진이 60초 선형 분배로 계산한 값)
     */
    public void broadcast(long stockId, long currentPrice, long volumeDelta) {
        LocalDate tradingDay = gameClock.currentTradingDay();
        if (!tradingDay.equals(cachedTradingDay)) {
            dailyVolumeByStock.clear();
            dailyHighByStock.clear();
            dailyLowByStock.clear();
            latestByStock.clear();
            cachedTradingDay = tradingDay;
        }

        // 등락률 기준가는 15분마다 갱신된다: 경계가 바뀌면 기준가 캐시를 비워 종목별로 다시 seed 한다.
        Instant baselineMark = gameClock.currentBaselineMark().toInstant();
        if (!baselineMark.equals(cachedBaselineMark)) {
            baselineByStock.clear();
            cachedBaselineMark = baselineMark;
        }

        if (!dailyVolumeByStock.containsKey(stockId)) {
            seedDaily(stockId, tradingDay);
        }
        if (!baselineByStock.containsKey(stockId)) {
            baselineByStock.put(stockId, loadBaseline(stockId, baselineMark));  // null 도 저장해 매 틱 재조회를 막는다
        }

        long volume = dailyVolumeByStock.get(stockId) + volumeDelta;
        dailyVolumeByStock.put(stockId, volume);
        long high = extreme(dailyHighByStock, stockId, currentPrice, true);
        long low = extreme(dailyLowByStock, stockId, currentPrice, false);

        Long baseline = baselineByStock.get(stockId);
        long changeAmount = baseline != null ? currentPrice - baseline : 0;
        BigDecimal changeRate = changeRate(currentPrice, baseline);
        OffsetDateTime asOf = gameClock.now().toOffsetDateTime();

        StockPriceEvent event = new StockPriceEvent(stockId, currentPrice, changeRate, volume, asOf);
        latestByStock.put(stockId, event);  // 거래량 랭킹 브로드캐스트가 재사용할 최신 스냅샷

        publisher.publish(event);
        publisher.publishDetail(new StockDetailPriceEvent(
                stockId, currentPrice, changeAmount, changeRate, high, low, volume, asOf));
    }

    /**
     * 현재 거래일 기준 종목별 최신 시세 이벤트 스냅샷. 거래량 랭킹 브로드캐스트가 매 틱 재사용한다.
     * 엔진 스케줄러(단일 스레드)에서 broadcast 직후에만 호출하는 것을 전제로 방어적 복사만 한다.
     */
    public List<StockPriceEvent> latestSnapshot() {
        return new ArrayList<>(latestByStock.values());
    }

    /**
     * 거래일 시작(또는 장중 재시작) 시 종목의 당일 누적 거래량·고가·저가 기준값을 DB 에서 1회 채운다.
     *
     * <p>재시작 시점의 진행 중 1분봉(아직 미저장) 부분 거래량은 seed 에 포함되지 않아 최대 1분 미만
     * 과소 집계될 수 있으나, 다음 거래일이면 개장부터 0 에서 정확히 누적되므로 게임 용도로는 무시한다.
     */
    private void seedDaily(long stockId, LocalDate tradingDay) {
        ZoneId zone = gameClock.now().getZone();
        Instant dayOpen = ZonedDateTime.of(tradingDay, GameClock.OPEN, zone).toInstant();
        Instant now = gameClock.now().toInstant();

        DailySeed s = stockPriceRepository.findDailySeed(stockId, dayOpen, now);
        dailyVolumeByStock.put(stockId, s.getVolume());
        dailyHighByStock.put(stockId, s.getHigh());  // null 가능 → 첫 틱에서 현재가로 초기화
        dailyLowByStock.put(stockId, s.getLow());
    }

    /**
     * 등락률 기준가 = 직전 15분 경계({@code baselineMark}) 이전 마지막 봉의 종가.
     * 장 첫 15분(09:00~09:14)이나 직전 봉이 없으면 전일 종가로, 게임 데이터가 전무하면 null 로 떨어진다.
     */
    private Long loadBaseline(long stockId, Instant baselineMark) {
        return stockPriceRepository
                .findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(stockId, baselineMark)
                .map(StockPrice::getClosePrice)
                .orElse(null);
    }

    /**
     * 당일 고가(max) 또는 저가(min)를 현재가로 갱신하고 갱신값을 반환한다.
     * 저장값이 없으면(오늘 첫 시세) 현재가를 그대로 기준값으로 삼는다.
     */
    private static long extreme(Map<Long, Long> map, long stockId, long price, boolean high) {
        Long cur = map.get(stockId);
        long next = (cur == null) ? price : (high ? Math.max(cur, price) : Math.min(cur, price));
        map.put(stockId, next);
        return next;
    }

    /**
     * 기준가(직전 15분 경계 종가) 대비 등락률(%). 기준 봉이 없으면(baseline null) 0.
     * 계산식은 목록·상세 REST 와 반드시 같아야 하므로 {@link Percentages#percent} 를 공유한다(분모 0도 0 처리).
     */
    private BigDecimal changeRate(long currentPrice, Long baseline) {
        if (baseline == null) {
            return BigDecimal.ZERO;
        }
        return Percentages.percent(currentPrice - baseline, baseline);
    }
}
