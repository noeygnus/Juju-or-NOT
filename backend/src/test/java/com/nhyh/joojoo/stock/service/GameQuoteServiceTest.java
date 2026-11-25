package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.engine.LivePriceProvider;
import com.nhyh.joojoo.stock.engine.Ohlcv;
import com.nhyh.joojoo.stock.entity.StockPrice;
import com.nhyh.joojoo.stock.repository.StockPriceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class GameQuoteServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalDate DAY = LocalDate.of(2026, 9, 3);

    @Mock StockPriceRepository stockPriceRepository;
    @Mock LivePriceProvider livePriceProvider;
    @Mock GameClock gameClock;

    private GameQuoteService service;

    @BeforeEach
    void setUp() {
        // ChartAggregator는 순수 로직이라 실제 인스턴스로 집계까지 검증한다.
        service = new GameQuoteService(stockPriceRepository, gameClock, new ChartAggregator(),
                new GameBarLoader(stockPriceRepository, livePriceProvider, gameClock));
    }

    private void stubClock(boolean open, ZonedDateTime minuteStart) {
        given(gameClock.now()).willReturn(ZonedDateTime.now(ZONE));
        given(gameClock.currentTradingDay()).willReturn(DAY);
        given(gameClock.isOpen()).willReturn(open);
        if (open) {
            given(gameClock.currentMinuteStart()).willReturn(minuteStart);
            given(gameClock.currentMarketTime()).willReturn(minuteStart);
            given(gameClock.currentBaselineMark())
                    .willReturn(minuteStart.minusMinutes(minuteStart.getMinute() % 15));
        } else {
            given(gameClock.currentMarketTime())
                    .willReturn(ZonedDateTime.of(DAY, GameClock.CLOSE, ZONE));
            given(gameClock.currentBaselineMark())
                    .willReturn(ZonedDateTime.of(DAY, GameClock.CLOSE.minusMinutes(15), ZONE));
        }
    }

    private StockPrice bar(int h, int m, long o, long hi, long lo, long c, long v) {
        return StockPrice.builder()
                .stockId(1L)
                .minuteAt(ZonedDateTime.of(DAY, LocalTime.of(h, m), ZONE).toInstant())
                .openPrice(o).highPrice(hi).lowPrice(lo).closePrice(c).volume(v)
                .build();
    }

    private StockPrice prevBar(long close) {
        return StockPrice.builder()
                .stockId(1L)
                .minuteAt(ZonedDateTime.of(DAY.minusDays(1), LocalTime.of(17, 59), ZONE).toInstant())
                .openPrice(close).highPrice(close).lowPrice(close).closePrice(close).volume(1L)
                .build();
    }

    @Test
    @DisplayName("게임 데이터가 전혀 없으면 empty")
    void noData_empty() {
        stubClock(false, null);
        given(stockPriceRepository
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(eq(1L), any(), any()))
                .willReturn(List.of());
        given(stockPriceRepository
                .findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any()))
                .willReturn(Optional.empty());

        assertThat(service.currentQuote(1L)).isEmpty();
    }

    @Test
    @DisplayName("오늘 거래가 없고 전일 종가만 있으면 전일 종가로 유지하고 거래량 0")
    void noToday_usesPrevClose() {
        stubClock(false, null);
        given(stockPriceRepository
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(eq(1L), any(), any()))
                .willReturn(List.of());
        given(stockPriceRepository
                .findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any()))
                .willReturn(Optional.of(prevBar(50_000)));

        GameQuote q = service.currentQuote(1L).orElseThrow();

        assertThat(q.currentPrice()).isEqualTo(50_000);
        assertThat(q.open()).isEqualTo(50_000);
        assertThat(q.high()).isEqualTo(50_000);
        assertThat(q.low()).isEqualTo(50_000);
        assertThat(q.volume()).isZero();
        assertThat(q.baseline()).isEqualTo(50_000);
    }

    @Test
    @DisplayName("폐장 후: 당일 완성 봉을 집계해 현재가=마지막 종가·시고저·거래량 합, 전일 종가 포함")
    void afterClose_aggregatesToday() {
        stubClock(false, null);
        given(stockPriceRepository
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(eq(1L), any(), any()))
                .willReturn(List.of(
                        bar(9, 0, 100, 110, 90, 105, 10),
                        bar(9, 1, 105, 120, 100, 115, 20)));
        given(stockPriceRepository
                .findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any()))
                .willReturn(Optional.of(prevBar(95)));

        GameQuote q = service.currentQuote(1L).orElseThrow();

        assertThat(q.open()).isEqualTo(100);
        assertThat(q.high()).isEqualTo(120);
        assertThat(q.low()).isEqualTo(90);
        assertThat(q.currentPrice()).isEqualTo(115); // 마지막 종가
        assertThat(q.volume()).isEqualTo(30);
        assertThat(q.baseline()).isEqualTo(95);
    }

    @Test
    @DisplayName("장중: 진행 중 봉(live)까지 당일 집계에 반영한다")
    void open_mergesLive() {
        stubClock(true, ZonedDateTime.of(DAY, LocalTime.of(9, 2), ZONE));
        given(stockPriceRepository
                .findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(eq(1L), any(), any()))
                .willReturn(List.of(
                        bar(9, 0, 100, 110, 90, 105, 10),
                        bar(9, 1, 105, 120, 100, 115, 20)));
        given(livePriceProvider.currentMinuteBar(1L))
                .willReturn(Optional.of(new Ohlcv(115, 130, 110, 128, 5)));
        given(stockPriceRepository
                .findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any()))
                .willReturn(Optional.of(prevBar(95)));

        GameQuote q = service.currentQuote(1L).orElseThrow();

        assertThat(q.currentPrice()).isEqualTo(128); // live 종가
        assertThat(q.high()).isEqualTo(130);         // live 고가 반영
        assertThat(q.volume()).isEqualTo(35);        // 10+20+5
    }
}
