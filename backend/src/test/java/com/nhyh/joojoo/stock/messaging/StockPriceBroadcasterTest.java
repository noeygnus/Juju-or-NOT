package com.nhyh.joojoo.stock.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.dto.StockDetailPriceEvent;
import com.nhyh.joojoo.stock.dto.StockPriceEvent;
import com.nhyh.joojoo.stock.entity.StockPrice;
import com.nhyh.joojoo.stock.repository.DailySeed;
import com.nhyh.joojoo.stock.repository.StockPriceRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StockPriceBroadcasterTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDate DAY1 = LocalDate.of(2026, 9, 14);
    private static final ZonedDateTime T1 = ZonedDateTime.of(2026, 9, 14, 9, 0, 30, 0, SEOUL);

    @Mock
    private StockPriceRepository stockPriceRepository;
    @Mock
    private StockPricePublisher publisher;
    @Mock
    private GameClock gameClock;

    @InjectMocks
    private StockPriceBroadcaster broadcaster;

    private void stubDay(LocalDate day, ZonedDateTime now) {
        given(gameClock.currentTradingDay()).willReturn(day);
        given(gameClock.now()).willReturn(now);
        // 엔진은 장중에만 broadcast 하므로 기준 경계는 현재 시각을 15분 그리드로 내린 값이다.
        given(gameClock.currentBaselineMark())
                .willReturn(now.truncatedTo(ChronoUnit.MINUTES).minusMinutes(now.getMinute() % 15));
    }

    /** 당일 저장 봉 집계 seed 값(high/low/volume)을 흉내내는 projection 구현. */
    private static DailySeed dailySeed(Long high, Long low, long volume) {
        return new DailySeed() {
            @Override
            public Long getHigh() {
                return high;
            }

            @Override
            public Long getLow() {
                return low;
            }

            @Override
            public long getVolume() {
                return volume;
            }
        };
    }

    private StockPrice bar(long closePrice) {
        return StockPrice.builder().stockId(1L).minuteAt(Instant.EPOCH).closePrice(closePrice).build();
    }

    private StockDetailPriceEvent captureDetail() {
        ArgumentCaptor<StockDetailPriceEvent> captor = ArgumentCaptor.forClass(StockDetailPriceEvent.class);
        then(publisher).should().publishDetail(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("첫 틱은 seed 후 목록·상세 두 토픽으로 발행하고, 상세엔 변동금액·고저를 채운다")
    void 첫_틱_목록_상세_발행() {
        stubDay(DAY1, T1);
        given(stockPriceRepository.findDailySeed(anyLong(), any(), any()))
                .willReturn(dailySeed(83_000L, 79_000L, 1_000L));
        given(stockPriceRepository.findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any()))
                .willReturn(Optional.of(bar(80_000L)));

        broadcaster.broadcast(1L, 82_000L, 50L);

        // 목록 이벤트도 그대로 발행
        then(publisher).should().publish(any(StockPriceEvent.class));

        StockDetailPriceEvent e = captureDetail();
        assertThat(e.stockId()).isEqualTo(1L);
        assertThat(e.currentPrice()).isEqualTo(82_000L);
        assertThat(e.volume()).isEqualTo(1_050L);                 // 1000(seed) + 50
        assertThat(e.highPrice()).isEqualTo(83_000L);             // max(83000, 82000)
        assertThat(e.lowPrice()).isEqualTo(79_000L);              // min(79000, 82000)
        assertThat(e.changeAmount()).isEqualTo(2_000L);           // 82000 - 80000
        assertThat(e.changeRate()).isEqualByComparingTo("2.50");  // 2000/80000*100
        assertThat(e.asOf()).isEqualTo(OffsetDateTime.parse("2026-09-14T09:00:30+09:00"));
    }

    @Test
    @DisplayName("당일 고가·저가는 이후 틱의 현재가로 갱신된다")
    void 당일_고저_갱신() {
        stubDay(DAY1, T1);
        given(stockPriceRepository.findDailySeed(anyLong(), any(), any()))
                .willReturn(dailySeed(83_000L, 79_000L, 0L));
        given(stockPriceRepository.findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any()))
                .willReturn(Optional.empty());

        broadcaster.broadcast(1L, 82_000L, 0L);   // 기존 범위 내
        broadcaster.broadcast(1L, 84_500L, 0L);   // 신고가
        broadcaster.broadcast(1L, 78_000L, 0L);   // 신저가

        ArgumentCaptor<StockDetailPriceEvent> captor = ArgumentCaptor.forClass(StockDetailPriceEvent.class);
        then(publisher).should(times(3)).publishDetail(captor.capture());
        StockDetailPriceEvent last = captor.getAllValues().get(2);
        assertThat(last.highPrice()).isEqualTo(84_500L);
        assertThat(last.lowPrice()).isEqualTo(78_000L);
    }

    @Test
    @DisplayName("오늘 봉이 없으면(seed high/low null) 첫 시세 현재가가 고가·저가가 된다")
    void 오늘_봉_없음_현재가로_고저_시작() {
        stubDay(DAY1, T1);
        given(stockPriceRepository.findDailySeed(anyLong(), any(), any()))
                .willReturn(dailySeed(null, null, 0L));
        given(stockPriceRepository.findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any()))
                .willReturn(Optional.empty());

        broadcaster.broadcast(1L, 82_000L, 10L);

        StockDetailPriceEvent e = captureDetail();
        assertThat(e.highPrice()).isEqualTo(82_000L);
        assertThat(e.lowPrice()).isEqualTo(82_000L);
        assertThat(e.volume()).isEqualTo(10L);
        assertThat(e.changeAmount()).isZero();                    // prevClose 없음
        assertThat(e.changeRate()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("같은 거래일의 다음 틱은 재조회 없이 누적 거래량만 더한다")
    void 다음_틱_누적() {
        stubDay(DAY1, T1);
        given(stockPriceRepository.findDailySeed(anyLong(), any(), any()))
                .willReturn(dailySeed(83_000L, 79_000L, 1_000L));
        given(stockPriceRepository.findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any()))
                .willReturn(Optional.of(bar(80_000L)));

        broadcaster.broadcast(1L, 82_000L, 50L);
        broadcaster.broadcast(1L, 82_100L, 30L);

        then(stockPriceRepository).should(times(1)).findDailySeed(eq(1L), any(), any());

        ArgumentCaptor<StockDetailPriceEvent> captor = ArgumentCaptor.forClass(StockDetailPriceEvent.class);
        then(publisher).should(times(2)).publishDetail(captor.capture());
        assertThat(captor.getAllValues().get(1).volume()).isEqualTo(1_080L);  // 1000 + 50 + 30
    }

    @Test
    @DisplayName("거래일이 바뀌면 캐시를 비우고 새 거래일 기준으로 다시 seed 한다")
    void 거래일_전환_재seed() {
        stubDay(DAY1, T1);
        given(stockPriceRepository.findDailySeed(anyLong(), any(), any()))
                .willReturn(dailySeed(83_000L, 79_000L, 1_000L));
        given(stockPriceRepository.findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any()))
                .willReturn(Optional.of(bar(80_000L)));
        broadcaster.broadcast(1L, 82_000L, 50L);

        stubDay(LocalDate.of(2026, 9, 15), ZonedDateTime.of(2026, 9, 15, 9, 0, 30, 0, SEOUL));
        given(stockPriceRepository.findDailySeed(anyLong(), any(), any()))
                .willReturn(dailySeed(null, null, 0L));
        broadcaster.broadcast(1L, 83_000L, 20L);

        then(stockPriceRepository).should(times(2)).findDailySeed(eq(1L), any(), any());

        ArgumentCaptor<StockDetailPriceEvent> captor = ArgumentCaptor.forClass(StockDetailPriceEvent.class);
        then(publisher).should(times(2)).publishDetail(captor.capture());
        assertThat(captor.getAllValues().get(1).volume()).isEqualTo(20L);  // 재seed(0) + 20
    }

    @Test
    @DisplayName("15분 경계가 바뀌면 기준가를 다시 조회해 새 기준으로 등락률을 계산한다")
    void 기준가_15분_경계_갱신() {
        // 09:00 구간(mark 09:00): 기준가 80000 → 82000 은 +2.50%
        stubDay(DAY1, T1);   // 09:00:30
        given(stockPriceRepository.findDailySeed(anyLong(), any(), any()))
                .willReturn(dailySeed(null, null, 0L));
        given(stockPriceRepository.findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any()))
                .willReturn(Optional.of(bar(80_000L)), Optional.of(bar(82_000L)));

        broadcaster.broadcast(1L, 82_000L, 0L);

        // 09:15 구간(mark 09:15)으로 진입: 기준가 재조회 → 82000, 같은 값이면 0.00%
        stubDay(DAY1, ZonedDateTime.of(2026, 9, 14, 9, 15, 5, 0, SEOUL));
        broadcaster.broadcast(1L, 82_000L, 0L);

        then(stockPriceRepository).should(times(2))
                .findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(eq(1L), any());
        then(stockPriceRepository).should(times(1)).findDailySeed(eq(1L), any(), any());  // 같은 거래일이라 seed 1회

        ArgumentCaptor<StockDetailPriceEvent> captor = ArgumentCaptor.forClass(StockDetailPriceEvent.class);
        then(publisher).should(times(2)).publishDetail(captor.capture());
        assertThat(captor.getAllValues().get(0).changeRate()).isEqualByComparingTo("2.50");   // 82000/80000
        assertThat(captor.getAllValues().get(1).changeRate()).isEqualByComparingTo("0.00");   // 82000/82000
        assertThat(captor.getAllValues().get(1).changeAmount()).isZero();
    }

    @Test
    @DisplayName("latestSnapshot은 종목별 최신 시세 이벤트(현재가·누적 거래량)를 담는다")
    void latestSnapshot_종목별_최신_담음() {
        stubDay(DAY1, T1);
        given(stockPriceRepository.findDailySeed(anyLong(), any(), any()))
                .willReturn(dailySeed(83_000L, 79_000L, 1_000L));
        given(stockPriceRepository.findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(anyLong(), any()))
                .willReturn(Optional.of(bar(80_000L)));

        broadcaster.broadcast(1L, 82_000L, 50L);    // 누적 1000 + 50
        broadcaster.broadcast(2L, 50_000L, 200L);   // 누적 1000 + 200

        List<StockPriceEvent> snapshot = broadcaster.latestSnapshot();
        assertThat(snapshot).extracting(StockPriceEvent::stockId).containsExactlyInAnyOrder(1L, 2L);
        StockPriceEvent s1 = snapshot.stream().filter(e -> e.stockId() == 1L).findFirst().orElseThrow();
        assertThat(s1.currentPrice()).isEqualTo(82_000L);
        assertThat(s1.volume()).isEqualTo(1_050L);
    }

    @Test
    @DisplayName("거래일이 바뀌면 latestSnapshot도 비워져 새 거래일 종목만 남는다")
    void latestSnapshot_거래일_전환_초기화() {
        stubDay(DAY1, T1);
        given(stockPriceRepository.findDailySeed(anyLong(), any(), any()))
                .willReturn(dailySeed(83_000L, 79_000L, 1_000L));
        given(stockPriceRepository.findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(anyLong(), any()))
                .willReturn(Optional.of(bar(80_000L)));
        broadcaster.broadcast(1L, 82_000L, 50L);
        broadcaster.broadcast(2L, 50_000L, 20L);
        assertThat(broadcaster.latestSnapshot()).hasSize(2);

        // 새 거래일에는 종목 1만 틱 발생 → 이전 거래일 종목 2는 스냅샷에서 사라져야 한다.
        stubDay(LocalDate.of(2026, 9, 15), ZonedDateTime.of(2026, 9, 15, 9, 0, 30, 0, SEOUL));
        given(stockPriceRepository.findDailySeed(anyLong(), any(), any()))
                .willReturn(dailySeed(null, null, 0L));
        broadcaster.broadcast(1L, 83_000L, 20L);

        assertThat(broadcaster.latestSnapshot()).extracting(StockPriceEvent::stockId)
                .containsExactly(1L);
    }
}
