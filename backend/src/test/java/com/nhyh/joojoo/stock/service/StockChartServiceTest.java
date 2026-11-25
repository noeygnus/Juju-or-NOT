package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.dto.ChartResponse;
import com.nhyh.joojoo.stock.dto.Interval;
import com.nhyh.joojoo.stock.dto.Period;
import com.nhyh.joojoo.stock.engine.LivePriceProvider;
import com.nhyh.joojoo.stock.engine.Ohlcv;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.entity.StockPrice;
import com.nhyh.joojoo.stock.repository.DailyPriceRepository;
import com.nhyh.joojoo.stock.repository.StockPriceRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class StockChartServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalDate DAY = LocalDate.of(2026, 9, 3);

    @Mock StockRepository stockRepository;
    @Mock StockPriceRepository stockPriceRepository;
    @Mock DailyPriceRepository dailyPriceRepository;
    @Mock LivePriceProvider livePriceProvider;
    @Mock GameClock gameClock;
    @Mock ChartAggregator chartAggregator;

    private StockChartService service;

    @BeforeEach
    void setUp() {
        service = new StockChartService(stockRepository, dailyPriceRepository, gameClock, chartAggregator,
                new GameBarLoader(stockPriceRepository, livePriceProvider, gameClock));
    }

    private void givenOpenClock(ZonedDateTime minuteStart) {
        given(gameClock.now()).willReturn(ZonedDateTime.now(ZONE)); // zone 용도
        given(gameClock.currentTradingDay()).willReturn(DAY);
        given(gameClock.isOpen()).willReturn(true);
        given(gameClock.currentMarketTime()).willReturn(minuteStart);
        // 진행 중 봉이 있는 경우에만 GameBarLoader가 호출한다(없는 테스트도 있어 lenient).
        lenient().when(gameClock.currentMinuteStart()).thenReturn(minuteStart);
    }

    private StockPrice savedBar(int h, int m) {
        StockPrice p = StockPrice.builder()
                .stockId(1L)
                .minuteAt(ZonedDateTime.of(DAY, LocalTime.of(h, m), ZONE).toInstant())
                .openPrice(100L).highPrice(110L).lowPrice(90L).closePrice(105L).volume(10L)
                .build();
        return p;
    }

    @Test
    @DisplayName("존재하지 않는 종목이면 STOCK_NOT_FOUND")
    void stockNotFound() {
        given(stockRepository.existsById(999L)).willReturn(false);

        assertThatThrownBy(() -> service.getChart(999L, Period.DAY, Interval.MINUTE_1))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.STOCK_NOT_FOUND);

        then(stockPriceRepository).should(never())
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(any(), any(), any());
    }

    @Test
    @DisplayName("봉이 없고 base 원천(daily_prices)도 없으면 MARKET_DATA_NOT_FOUND")
    void marketDataNotFound_whenNoCandlesAndNoDaily() {
        given(stockRepository.existsById(1L)).willReturn(true);
        givenOpenClock(ZonedDateTime.of(DAY, LocalTime.of(9, 8), ZONE));
        given(stockPriceRepository
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(eq(1L), any(), any()))
                .willReturn(List.of());
        given(livePriceProvider.currentMinuteBar(1L)).willReturn(Optional.empty());
        given(chartAggregator.aggregate(anyList(), eq(Interval.MINUTE_1))).willReturn(List.of());
        given(dailyPriceRepository.existsByStock_Id(1L)).willReturn(false);

        assertThatThrownBy(() -> service.getChart(1L, Period.DAY, Interval.MINUTE_1))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.MARKET_DATA_NOT_FOUND);
    }

    @Test
    @DisplayName("봉이 없어도 base 원천이 있으면 빈 배열을 반환한다")
    void emptyCandles_whenDailyExists() {
        given(stockRepository.existsById(1L)).willReturn(true);
        givenOpenClock(ZonedDateTime.of(DAY, LocalTime.of(9, 8), ZONE));
        given(stockPriceRepository
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(eq(1L), any(), any()))
                .willReturn(List.of());
        given(livePriceProvider.currentMinuteBar(1L)).willReturn(Optional.empty());
        given(chartAggregator.aggregate(anyList(), eq(Interval.MINUTE_1))).willReturn(List.of());
        given(dailyPriceRepository.existsByStock_Id(1L)).willReturn(true);

        ChartResponse result = service.getChart(1L, Period.DAY, Interval.MINUTE_1);

        assertThat(result.candles()).isEmpty();
    }

    @Test
    @DisplayName("장중에는 완성 분봉(DB) + 진행 중 분봉(live)을 합쳐 집계기에 넘긴다")
    void open_mergesSavedAndLive() {
        ZonedDateTime minuteStart = ZonedDateTime.of(DAY, LocalTime.of(9, 8), ZONE);
        given(stockRepository.existsById(1L)).willReturn(true);
        givenOpenClock(minuteStart);
        given(stockPriceRepository
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(eq(1L), any(), any()))
                .willReturn(List.of(savedBar(9, 0), savedBar(9, 1)));
        given(livePriceProvider.currentMinuteBar(1L))
                .willReturn(Optional.of(new Ohlcv(105, 106, 104, 106, 3)));
        List<ChartResponse.Candle> expected =
                List.of(new ChartResponse.Candle(minuteStart.toOffsetDateTime(), 100, 110, 90, 106, 23));
        given(chartAggregator.aggregate(anyList(), eq(Interval.MINUTE_3))).willReturn(expected);

        ChartResponse result = service.getChart(1L, Period.DAY, Interval.MINUTE_3);

        assertThat(result.candles()).isEqualTo(expected);

        ArgumentCaptor<List<ChartAggregator.MinuteBar>> captor = ArgumentCaptor.forClass(List.class);
        then(chartAggregator).should().aggregate(captor.capture(), eq(Interval.MINUTE_3));
        assertThat(captor.getValue()).hasSize(3); // 완성 2 + live 1
        assertThat(captor.getValue().get(2).minuteStart()).isEqualTo(minuteStart);
    }

    @Test
    @DisplayName("WEEK는 기준일 포함 최근 7거래일(기준일-6일 09:00)부터 조회한다")
    void week_rangeIsSevenTradingDays() {
        given(stockRepository.existsById(1L)).willReturn(true);
        givenOpenClock(ZonedDateTime.of(DAY, LocalTime.of(9, 8), ZONE));
        given(stockPriceRepository
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(eq(1L), any(), any()))
                .willReturn(List.of());
        given(livePriceProvider.currentMinuteBar(1L)).willReturn(Optional.empty());
        given(chartAggregator.aggregate(anyList(), eq(Interval.DAY_1)))
                .willReturn(List.of(new ChartResponse.Candle(
                        ZonedDateTime.of(DAY, LocalTime.of(9, 0), ZONE).toOffsetDateTime(), 1, 1, 1, 1, 1)));

        service.getChart(1L, Period.WEEK, Interval.DAY_1);

        ArgumentCaptor<Instant> fromCaptor = ArgumentCaptor.forClass(Instant.class);
        then(stockPriceRepository).should()
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(
                        eq(1L), fromCaptor.capture(), any());
        Instant expectedFrom = ZonedDateTime.of(DAY.minusDays(6), LocalTime.of(9, 0), ZONE).toInstant();
        assertThat(fromCaptor.getValue()).isEqualTo(expectedFrom);
    }
}
