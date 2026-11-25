package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.engine.LivePriceProvider;
import com.nhyh.joojoo.stock.engine.Ohlcv;
import com.nhyh.joojoo.stock.entity.StockPrice;
import com.nhyh.joojoo.stock.repository.StockPriceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * 한 종목의 [from, toExclusive) 구간 완성 1분봉(stock_prices) + (장중이면) 진행 중 1분봉(엔진 인메모리)을
 * 시각 오름차순 MinuteBar 목록으로 로드한다. 차트(StockChartService)와 시세 스냅샷(GameQuoteService)이 공유.
 */
@Component
@RequiredArgsConstructor
class GameBarLoader {

    private final StockPriceRepository stockPriceRepository;
    private final LivePriceProvider livePriceProvider;
    private final GameClock gameClock;

    List<ChartAggregator.MinuteBar> load(long stockId, Instant from, Instant toExclusive, boolean open) {
        ZoneId zone = gameClock.now().getZone();

        List<ChartAggregator.MinuteBar> bars = new ArrayList<>();
        for (StockPrice p : stockPriceRepository
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(
                        stockId, from, toExclusive)) {
            bars.add(new ChartAggregator.MinuteBar(p.getMinuteAt().atZone(zone),
                    new Ohlcv(p.getOpenPrice(), p.getHighPrice(), p.getLowPrice(),
                            p.getClosePrice(), p.getVolume())));
        }
        if (open) {
            livePriceProvider.currentMinuteBar(stockId).ifPresent(o ->
                    bars.add(new ChartAggregator.MinuteBar(gameClock.currentMinuteStart(), o)));
        }
        return bars;
    }
}
