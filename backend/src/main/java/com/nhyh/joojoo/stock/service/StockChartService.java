package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.dto.ChartResponse;
import com.nhyh.joojoo.stock.dto.Interval;
import com.nhyh.joojoo.stock.dto.Period;
import com.nhyh.joojoo.stock.repository.DailyPriceRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * 종목 차트 조회. 완성된 1분봉(stock_prices) + 진행 중 1분봉(엔진 인메모리)을 모아 interval 캔들로 집계한다.
 * 조회 범위·기준 거래일·장중 여부는 GameClock 기준.
 * 봉이 하나도 없고 base 원천(daily_prices)도 없으면 MARKET_DATA_NOT_FOUND, 있으면 빈 배열.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockChartService {

    private static final int WEEK_TRADING_DAYS = 7;

    private final StockRepository stockRepository;
    private final DailyPriceRepository dailyPriceRepository;
    private final GameClock gameClock;
    private final ChartAggregator chartAggregator;
    private final GameBarLoader gameBarLoader;

    public ChartResponse getChart(Long stockId, Period period, Interval interval) {
        if (!stockRepository.existsById(stockId)) {
            throw new CustomException(ErrorCode.STOCK_NOT_FOUND);
        }

        ZoneId zone = gameClock.now().getZone();
        LocalDate tradingDay = gameClock.currentTradingDay();
        boolean open = gameClock.isOpen();

        LocalDate fromDay = (period == Period.WEEK)
                ? tradingDay.minusDays(WEEK_TRADING_DAYS - 1)
                : tradingDay;
        ZonedDateTime from = ZonedDateTime.of(fromDay, GameClock.OPEN, zone);
        // 장중이면 진행 중 분 직전까지가 완성 봉, 폐장이면 기준일 마감 시각까지 (GameClock 공용 정의)
        ZonedDateTime toExclusive = gameClock.currentMarketTime();

        List<ChartAggregator.MinuteBar> bars =
                gameBarLoader.load(stockId, from.toInstant(), toExclusive.toInstant(), open);

        List<ChartResponse.Candle> candles = chartAggregator.aggregate(bars, interval);

        if (candles.isEmpty() && !dailyPriceRepository.existsByStock_Id(stockId)) {
            throw new CustomException(ErrorCode.MARKET_DATA_NOT_FOUND);
        }
        return new ChartResponse(candles);
    }
}
