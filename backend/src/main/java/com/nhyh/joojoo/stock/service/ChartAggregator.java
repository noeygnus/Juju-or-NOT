package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.dto.ChartResponse;
import com.nhyh.joojoo.stock.dto.Interval;
import com.nhyh.joojoo.stock.engine.Ohlcv;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 게임 1분봉 목록을 interval 단위 캔들로 집계한다.
 * 각 거래일 09:00을 기준으로 버킷팅하며(09:00 이전 봉은 24시간 장의 전날 거래일 소속), 버킷 시작 시각이
 * 날짜를 포함하므로 서로 다른 거래일은 자동으로 분리된다. 폐장 구간에는 1분봉이 없으므로 새 봉도 생기지 않는다.
 * open=버킷 첫 봉 시가, high=max, low=min, close=버킷 마지막 봉 종가, volume=합.
 */
@Component
public class ChartAggregator {

    /** 시각 오름차순 1분봉들을 interval 캔들로 집계(진행 중 봉도 목록에 포함해 넘기면 마지막 버킷에 반영됨). */
    public List<ChartResponse.Candle> aggregate(List<MinuteBar> minuteBars, Interval interval) {
        Map<ZonedDateTime, Agg> buckets = new LinkedHashMap<>();
        for (MinuteBar bar : minuteBars) {
            ZonedDateTime start = bucketStartOf(bar.minuteStart(), interval);
            Agg agg = buckets.get(start);
            if (agg == null) {
                buckets.put(start, new Agg(bar.ohlcv()));
            } else {
                agg.merge(bar.ohlcv());
            }
        }
        List<ChartResponse.Candle> candles = new ArrayList<>(buckets.size());
        buckets.forEach((start, agg) -> candles.add(agg.toCandle(start)));
        candles.sort(Comparator.comparing(ChartResponse.Candle::time));
        return candles;
    }

    /** 봉이 속한 버킷의 시작 시각. 그 거래일 09:00 기준으로 interval 폭만큼 내림. 일봉은 그 거래일 09:00. */
    private ZonedDateTime bucketStartOf(ZonedDateTime time, Interval interval) {
        ZonedDateTime open = time.with(GameClock.OPEN);
        if (time.isBefore(open)) {
            open = open.minusDays(1);   // 09:00 이전 봉은 전날 거래일(24시간 장)
        }
        if (interval.isWholeDay()) {
            return open;
        }
        long minutesSinceOpen = Duration.between(open, time).toMinutes();
        long idx = minutesSinceOpen / interval.getBucketMinutes();
        return open.plusMinutes(idx * interval.getBucketMinutes());
    }

    /** 집계 입력: 한 개의 게임 1분봉(시작 시각 + OHLCV). */
    public record MinuteBar(ZonedDateTime minuteStart, Ohlcv ohlcv) {
    }

    /** 버킷 누적기(가변). */
    private static final class Agg {
        private final long open;
        private long high;
        private long low;
        private long close;
        private long volume;

        private Agg(Ohlcv o) {
            this.open = o.open();
            this.high = o.high();
            this.low = o.low();
            this.close = o.close();
            this.volume = o.volume();
        }

        private void merge(Ohlcv o) {
            this.high = Math.max(high, o.high());
            this.low = Math.min(low, o.low());
            this.close = o.close();
            this.volume += o.volume();
        }

        private ChartResponse.Candle toCandle(ZonedDateTime start) {
            return new ChartResponse.Candle(start.toOffsetDateTime(), open, high, low, close, volume);
        }
    }
}
