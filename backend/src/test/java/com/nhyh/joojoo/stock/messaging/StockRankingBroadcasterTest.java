package com.nhyh.joojoo.stock.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.dto.StockPriceEvent;
import com.nhyh.joojoo.stock.dto.StockRankingResponse;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.repository.StockRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class StockRankingBroadcasterTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 9, 3, 14, 32, 0, 0, SEOUL);

    @Mock
    private StockPriceBroadcaster priceBroadcaster;
    @Mock
    private StockPricePublisher publisher;
    @Mock
    private StockRepository stockRepository;
    @Mock
    private GameClock gameClock;

    @InjectMocks
    private StockRankingBroadcaster rankingBroadcaster;

    @Test
    @DisplayName("거래량 내림차순으로 정렬해 상위 limit개만 종목명과 함께 발행한다")
    void broadcast_sortsByVolumeDescAndLimits() {
        given(priceBroadcaster.latestSnapshot()).willReturn(List.of(
                event(2L, 188_400, "-0.70", 12_430_000),
                event(1L, 82_100, "1.20", 15_234_000),
                event(3L, 51_900, "2.59", 9_810_000)));
        givenStocks(stock(1L, "삼성전자"), stock(2L, "NAVER"), stock(3L, "카카오"));
        given(gameClock.now()).willReturn(NOW);

        rankingBroadcaster.broadcast(2);

        StockRankingResponse published = capturePublished();
        assertThat(published.asOf()).isEqualTo(OffsetDateTime.parse("2026-09-03T14:32:00+09:00"));
        assertThat(published.stocks()).extracting(StockRankingResponse.Item::stockId)
                .containsExactly(1L, 2L);
        assertThat(published.stocks().get(0).name()).isEqualTo("삼성전자");
        assertThat(published.stocks().get(0).currentPrice()).isEqualTo(82_100);
        assertThat(published.stocks().get(0).changeRate()).isEqualByComparingTo(new BigDecimal("1.20"));
    }

    @Test
    @DisplayName("거래량이 같으면 stockId 오름차순으로 정렬한다")
    void broadcast_tieBreakByStockIdAsc() {
        given(priceBroadcaster.latestSnapshot()).willReturn(List.of(
                event(3L, 1_000, "0.00", 500),
                event(1L, 1_000, "0.00", 500)));
        givenStocks(stock(1L, "A"), stock(3L, "C"));
        given(gameClock.now()).willReturn(NOW);

        rankingBroadcaster.broadcast(5);

        assertThat(capturePublished().stocks()).extracting(StockRankingResponse.Item::stockId)
                .containsExactly(1L, 3L);
    }

    @Test
    @DisplayName("최신 시세 스냅샷이 비어 있으면 발행하지 않는다")
    void broadcast_emptySnapshot_doesNotPublish() {
        given(priceBroadcaster.latestSnapshot()).willReturn(List.of());

        rankingBroadcaster.broadcast(5);

        then(publisher).should(never()).publishRankings(org.mockito.ArgumentMatchers.any());
        then(stockRepository).should(never()).findAll();
    }

    @Test
    @DisplayName("종목명은 최초 1회만 조회해 캐시한다")
    void broadcast_cachesStockNames() {
        given(priceBroadcaster.latestSnapshot()).willReturn(List.of(event(1L, 82_100, "1.20", 100)));
        givenStocks(stock(1L, "삼성전자"));
        given(gameClock.now()).willReturn(NOW);

        rankingBroadcaster.broadcast(5);
        rankingBroadcaster.broadcast(5);

        then(stockRepository).should(times(1)).findAll();
    }

    // ----- helpers -----

    private StockRankingResponse capturePublished() {
        ArgumentCaptor<StockRankingResponse> captor = ArgumentCaptor.forClass(StockRankingResponse.class);
        then(publisher).should().publishRankings(captor.capture());
        return captor.getValue();
    }

    private void givenStocks(Stock... stocks) {
        given(stockRepository.findAll()).willReturn(List.of(stocks));
    }

    private StockPriceEvent event(long stockId, long currentPrice, String changeRate, long volume) {
        return new StockPriceEvent(stockId, currentPrice, new BigDecimal(changeRate), volume, NOW.toOffsetDateTime());
    }

    private Stock stock(Long id, String name) {
        Stock stock = Stock.builder().code("C" + id).name(name).aliasName(name).build();
        ReflectionTestUtils.setField(stock, "id", id);
        return stock;
    }
}
