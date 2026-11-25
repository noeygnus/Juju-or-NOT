package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.dto.ChartResponse;
import com.nhyh.joojoo.stock.dto.Interval;
import com.nhyh.joojoo.stock.entity.StockPrice;
import com.nhyh.joojoo.stock.repository.StockPriceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 종목의 현재 게임 시세 스냅샷(현재가·당일 시고저·당일 누적 거래량·등락률 기준가)을 계산한다.
 * 상세·목록 API가 KRX 일봉 대신 이 게임 시세를 쓰도록 이관하는 데 사용.
 * 당일 집계는 차트와 동일하게 ChartAggregator(DAY_1)로 하여 정의를 일치시킨다.
 * 등락률 기준가는 직전 15분 경계(GameClock.currentBaselineMark) 이전 마지막 봉의 종가다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GameQuoteService {

    private final StockPriceRepository stockPriceRepository;
    private final GameClock gameClock;
    private final ChartAggregator chartAggregator;
    private final GameBarLoader gameBarLoader;

    /**
     * 현재 게임 시세 스냅샷. 게임 데이터가 전혀 없으면 empty.
     *
     * <p>목록 API는 종목마다 이 메서드를 호출한다. 현재 규모(파일럿)에선 충분하지만, 종목 수가 커지면
     * 종목별 당일 봉 로드가 부담이므로 배치 조회 또는 DB 측 집계(GROUP BY stock_id)로 개선할 것.
     */
    public Optional<GameQuote> currentQuote(long stockId) {
        ZoneId zone = gameClock.now().getZone();
        LocalDate tradingDay = gameClock.currentTradingDay();
        boolean open = gameClock.isOpen();

        Instant dayOpen = ZonedDateTime.of(tradingDay, GameClock.OPEN, zone).toInstant();
        Instant toExclusive = gameClock.currentMarketTime().toInstant();

        // 당일 완성 1분봉 + 진행 중 봉
        List<ChartAggregator.MinuteBar> bars = gameBarLoader.load(stockId, dayOpen, toExclusive, open);

        // 등락률 기준가 = 직전 15분 경계 이전 가장 최근 봉의 종가(장 첫 15분·직전 봉 없음이면 전일 종가)
        Instant baselineMark = gameClock.currentBaselineMark().toInstant();
        Long baseline = stockPriceRepository
                .findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(stockId, baselineMark)
                .map(StockPrice::getClosePrice)
                .orElse(null);

        if (bars.isEmpty()) {
            if (baseline == null) {
                return Optional.empty(); // 게임 데이터 전무
            }
            // 오늘 거래 없음: 기준가로 유지, 거래량 0
            return Optional.of(new GameQuote(baseline, baseline, baseline, baseline, 0L, baseline));
        }

        ChartResponse.Candle today = chartAggregator.aggregate(bars, Interval.DAY_1).get(0);
        return Optional.of(new GameQuote(
                today.close(), today.open(), today.high(), today.low(), today.volume(), baseline));
    }
}
