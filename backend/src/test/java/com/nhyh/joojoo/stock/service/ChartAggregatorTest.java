package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.stock.dto.ChartResponse;
import com.nhyh.joojoo.stock.dto.Interval;
import com.nhyh.joojoo.stock.engine.Ohlcv;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ChartAggregatorTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private final ChartAggregator aggregator = new ChartAggregator();

    // 2026-09-03 09:mm 의 1분봉 (o/h/l/c/v)
    private ChartAggregator.MinuteBar bar(int h, int m, long open, long high, long low, long close, long vol) {
        ZonedDateTime t = ZonedDateTime.of(LocalDate.of(2026, 9, 3), LocalTime.of(h, m), ZONE);
        return new ChartAggregator.MinuteBar(t, new Ohlcv(open, high, low, close, vol));
    }

    private ZonedDateTime at(int y, int mo, int d, int h, int m) {
        return ZonedDateTime.of(y, mo, d, h, m, 0, 0, ZONE);
    }

    @Test
    @DisplayName("3분봉: 09:00~09:02를 묶어 open=첫·high=max·low=min·close=마지막·volume=합, time=09:00")
    void minute3_aggregatesBucket() {
        List<ChartResponse.Candle> candles = aggregator.aggregate(List.of(
                bar(9, 0, 100, 110, 95, 105, 10),
                bar(9, 1, 105, 120, 100, 115, 20),
                bar(9, 2, 115, 118, 90, 92, 30)
        ), Interval.MINUTE_3);

        assertThat(candles).hasSize(1);
        ChartResponse.Candle c = candles.get(0);
        assertThat(c.time()).isEqualTo(at(2026, 9, 3, 9, 0).toOffsetDateTime());
        assertThat(c.open()).isEqualTo(100);
        assertThat(c.high()).isEqualTo(120);
        assertThat(c.low()).isEqualTo(90);
        assertThat(c.close()).isEqualTo(92);
        assertThat(c.volume()).isEqualTo(60);
    }

    @Test
    @DisplayName("3분봉: 09:03부터는 다음 버킷으로 나뉜다")
    void minute3_splitsAtBoundary() {
        List<ChartResponse.Candle> candles = aggregator.aggregate(List.of(
                bar(9, 2, 100, 100, 100, 100, 1),
                bar(9, 3, 200, 200, 200, 200, 1)
        ), Interval.MINUTE_3);

        assertThat(candles).extracting(ChartResponse.Candle::time)
                .containsExactly(at(2026, 9, 3, 9, 0).toOffsetDateTime(),
                        at(2026, 9, 3, 9, 3).toOffsetDateTime());
    }

    @Test
    @DisplayName("1시간봉: 09:00~09:59는 09:00 버킷, 17:59는 17:00 버킷(18:00 봉 없음)")
    void hour1_buckets() {
        List<ChartResponse.Candle> candles = aggregator.aggregate(List.of(
                bar(9, 0, 100, 100, 100, 100, 1),
                bar(9, 59, 100, 100, 100, 100, 1),
                bar(10, 0, 100, 100, 100, 100, 1),
                bar(17, 59, 100, 100, 100, 100, 1)
        ), Interval.HOUR_1);

        assertThat(candles).extracting(ChartResponse.Candle::time)
                .containsExactly(
                        at(2026, 9, 3, 9, 0).toOffsetDateTime(),
                        at(2026, 9, 3, 10, 0).toOffsetDateTime(),
                        at(2026, 9, 3, 17, 0).toOffsetDateTime());
    }

    @Test
    @DisplayName("일봉: 하루의 모든 봉을 하나로 묶고 time은 그 날 09:00")
    void day1_wholeDay() {
        List<ChartResponse.Candle> candles = aggregator.aggregate(List.of(
                bar(9, 0, 100, 130, 90, 110, 5),
                bar(13, 30, 110, 140, 80, 120, 7),
                bar(17, 59, 120, 125, 118, 123, 3)
        ), Interval.DAY_1);

        assertThat(candles).hasSize(1);
        ChartResponse.Candle c = candles.get(0);
        assertThat(c.time()).isEqualTo(at(2026, 9, 3, 9, 0).toOffsetDateTime());
        assertThat(c.open()).isEqualTo(100);
        assertThat(c.high()).isEqualTo(140);
        assertThat(c.low()).isEqualTo(80);
        assertThat(c.close()).isEqualTo(123);
        assertThat(c.volume()).isEqualTo(15);
    }

    @Test
    @DisplayName("서로 다른 거래일은 한 버킷으로 묶지 않는다")
    void differentDays_notMerged() {
        List<ChartAggregator.MinuteBar> bars = new ArrayList<>();
        bars.add(new ChartAggregator.MinuteBar(at(2026, 9, 3, 9, 0), new Ohlcv(100, 100, 100, 100, 1)));
        bars.add(new ChartAggregator.MinuteBar(at(2026, 9, 4, 9, 0), new Ohlcv(200, 200, 200, 200, 1)));

        List<ChartResponse.Candle> candles = aggregator.aggregate(bars, Interval.DAY_1);

        assertThat(candles).extracting(ChartResponse.Candle::time)
                .containsExactly(at(2026, 9, 3, 9, 0).toOffsetDateTime(),
                        at(2026, 9, 4, 9, 0).toOffsetDateTime());
    }

    @Test
    @DisplayName("캔들은 time 오름차순으로 정렬되며, 입력이 비면 빈 목록이다")
    void ordering_and_empty() {
        assertThat(aggregator.aggregate(List.of(), Interval.MINUTE_1)).isEmpty();

        List<ChartResponse.Candle> candles = aggregator.aggregate(List.of(
                bar(9, 5, 100, 100, 100, 100, 1),
                bar(9, 0, 100, 100, 100, 100, 1)
        ), Interval.MINUTE_1);
        assertThat(candles).extracting(ChartResponse.Candle::time)
                .containsExactly(at(2026, 9, 3, 9, 0).toOffsetDateTime(),
                        at(2026, 9, 3, 9, 5).toOffsetDateTime());
    }

    // ----- 24시간 장: 09:00 이전 봉은 전날 거래일 -----

    private ChartAggregator.MinuteBar barAt(ZonedDateTime t, long price) {
        return new ChartAggregator.MinuteBar(t, new Ohlcv(price, price, price, price, 1));
    }

    @Test
    @DisplayName("24시간 장: 자정 이후~09:00 전 봉은 전날 거래일 09:00 기준으로 버킷팅된다")
    void allDay_earlyMorningBelongsToPrevTradingDay() {
        List<ChartResponse.Candle> hourly = aggregator.aggregate(List.of(
                barAt(at(2026, 10, 1, 23, 30), 100),
                barAt(at(2026, 10, 2, 0, 10), 200),
                barAt(at(2026, 10, 2, 8, 59), 300)
        ), Interval.HOUR_1);
        assertThat(hourly).extracting(ChartResponse.Candle::time)
                .containsExactly(at(2026, 10, 1, 23, 0).toOffsetDateTime(),
                        at(2026, 10, 2, 0, 0).toOffsetDateTime(),
                        at(2026, 10, 2, 8, 0).toOffsetDateTime());

        List<ChartResponse.Candle> daily = aggregator.aggregate(List.of(
                barAt(at(2026, 10, 1, 9, 0), 100),
                barAt(at(2026, 10, 2, 8, 59), 300),
                barAt(at(2026, 10, 2, 9, 0), 400)
        ), Interval.DAY_1);
        assertThat(daily).extracting(ChartResponse.Candle::time)
                .containsExactly(at(2026, 10, 1, 9, 0).toOffsetDateTime(),
                        at(2026, 10, 2, 9, 0).toOffsetDateTime());
        assertThat(daily.get(0).close()).isEqualTo(300);
    }
}
