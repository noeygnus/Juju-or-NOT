package com.nhyh.joojoo.stock.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.dto.StockRankingResponse;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.repository.StockRepository;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class StockRankingServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Mock
    ActiveUserGuard activeUserGuard;

    @Mock
    StockRepository stockRepository;

    @Mock
    GameQuoteService gameQuoteService;

    @Mock
    GameClock gameClock;

    @InjectMocks
    StockRankingService stockRankingService;

    @Test
    @DisplayName("당일 누적 거래량 내림차순으로 정렬하고 limit개만 반환한다")
    void getRankings_sortsByVolumeDescAndLimits() {
        givenClockOpen();
        Stock samsung = createStock(1L, "005930", "삼성전자");
        Stock naver = createStock(2L, "035420", "NAVER");
        Stock kakao = createStock(3L, "035720", "카카오");
        // findAll 순서는 거래량과 무관하게 섞여 있어도 결과는 거래량 내림차순이어야 한다.
        given(stockRepository.findAll()).willReturn(List.of(naver, samsung, kakao));
        given(gameQuoteService.currentQuote(1L))
                .willReturn(Optional.of(quote(82_100, 81_100L, 15_234_000)));
        given(gameQuoteService.currentQuote(2L))
                .willReturn(Optional.of(quote(188_400, 189_700L, 12_430_000)));
        given(gameQuoteService.currentQuote(3L))
                .willReturn(Optional.of(quote(50_000, 50_000L, 9_810_000)));

        StockRankingResponse result = stockRankingService.getRankings(7L, 2);

        assertThat(result.stocks()).hasSize(2);
        assertThat(result.stocks()).extracting(StockRankingResponse.Item::stockId)
                .containsExactly(1L, 2L);
        assertThat(result.stocks()).extracting(StockRankingResponse.Item::name)
                .containsExactly("삼성전자", "NAVER");
        assertThat(result.stocks().get(0).currentPrice()).isEqualTo(82_100);
    }

    @Test
    @DisplayName("거래량이 같으면 stockId 오름차순으로 정렬한다")
    void getRankings_tieBreakByStockIdAsc() {
        givenClockOpen();
        given(stockRepository.findAll())
                .willReturn(List.of(createStock(3L, "C", "C"), createStock(1L, "A", "A")));
        given(gameQuoteService.currentQuote(3L)).willReturn(Optional.of(quote(1_000, 1_000L, 500)));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.of(quote(1_000, 1_000L, 500)));

        StockRankingResponse result = stockRankingService.getRankings(7L, 5);

        assertThat(result.stocks()).extracting(StockRankingResponse.Item::stockId)
                .containsExactly(1L, 3L);
    }

    @Test
    @DisplayName("게임 시세가 없는 종목은 랭킹에서 제외한다")
    void getRankings_excludesStocksWithoutQuote() {
        givenClockOpen();
        given(stockRepository.findAll())
                .willReturn(List.of(createStock(1L, "005930", "삼성전자"), createStock(2L, "035420", "NAVER")));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.of(quote(82_100, 81_100L, 15_234_000)));
        given(gameQuoteService.currentQuote(2L)).willReturn(Optional.empty());

        StockRankingResponse result = stockRankingService.getRankings(7L, 5);

        assertThat(result.stocks()).extracting(StockRankingResponse.Item::stockId)
                .containsExactly(1L);
    }

    @Test
    @DisplayName("게임 시세가 있는 종목이 하나도 없으면 MARKET_DATA_NOT_FOUND 예외를 던진다")
    void getRankings_throwsMarketDataNotFound_whenNoQuotes() {
        given(stockRepository.findAll()).willReturn(List.of(createStock(1L, "005930", "삼성전자")));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> stockRankingService.getRankings(7L, 5))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.MARKET_DATA_NOT_FOUND);
    }

    @Test
    @DisplayName("전일 종가 대비 등락률을 소수 2자리로 계산하고, 전일 종가가 없으면 0으로 둔다")
    void getRankings_calculatesChangeRate() {
        givenClockOpen();
        given(stockRepository.findAll())
                .willReturn(List.of(createStock(1L, "005930", "삼성전자"), createStock(2L, "035420", "NAVER")));
        // 79000 -> 80000 = +1.2658.. -> 1.27
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.of(quote(80_000, 79_000L, 2_000)));
        // prevClose 없음 -> 0
        given(gameQuoteService.currentQuote(2L)).willReturn(Optional.of(quote(80_000, null, 1_000)));

        StockRankingResponse result = stockRankingService.getRankings(7L, 5);

        assertThat(result.stocks().get(0).changeRate()).isEqualByComparingTo(new BigDecimal("1.27"));
        assertThat(result.stocks().get(1).changeRate()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("전일 종가보다 하락하면 등락률은 음수로 소수 2자리 반올림된다")
    void getRankings_calculatesNegativeChangeRate() {
        givenClockOpen();
        given(stockRepository.findAll()).willReturn(List.of(createStock(1L, "005930", "삼성전자")));
        // 79000 -> 78000 = -1.2658.. -> -1.27
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.of(quote(78_000, 79_000L, 1_000)));

        StockRankingResponse result = stockRankingService.getRankings(7L, 5);

        assertThat(result.stocks().get(0).changeRate()).isEqualByComparingTo(new BigDecimal("-1.27"));
    }

    @Test
    @DisplayName("asOf는 GameClock.currentMarketTime()을 +09:00 오프셋으로 반환한다")
    void getRankings_asOf_reflectsMarketTime() {
        // 장중/폐장 판정은 GameClock의 책임(GameClockTest에서 검증), 여기선 위임·직렬화만 확인한다.
        given(gameClock.currentMarketTime())
                .willReturn(ZonedDateTime.of(2026, 9, 3, 18, 0, 0, 0, SEOUL));
        given(stockRepository.findAll()).willReturn(List.of(createStock(1L, "005930", "삼성전자")));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.of(quote(82_100, 81_100L, 15_234_000)));

        StockRankingResponse result = stockRankingService.getRankings(7L, 5);

        assertThat(result.asOf()).isEqualTo(OffsetDateTime.parse("2026-09-03T18:00:00+09:00"));
    }

    @Test
    @DisplayName("비활성 사용자면 종목을 조회하지 않고 USER_NOT_ACTIVE 예외를 전파한다")
    void getRankings_guardFirst() {
        given(activeUserGuard.requireActive(7L))
                .willThrow(new CustomException(ErrorCode.USER_NOT_ACTIVE));

        assertThatThrownBy(() -> stockRankingService.getRankings(7L, 5))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);
        then(stockRepository).should(never()).findAll();
    }

    // ----- helpers -----

    private void givenClockOpen() {
        given(gameClock.currentMarketTime())
                .willReturn(ZonedDateTime.of(2026, 9, 3, 14, 32, 0, 0, SEOUL));
    }

    private GameQuote quote(long currentPrice, Long prevClose, long volume) {
        return new GameQuote(currentPrice, currentPrice, currentPrice, currentPrice, volume, prevClose);
    }

    private Stock createStock(Long id, String code, String name) {
        Stock stock = Stock.builder().code(code).name(name).aliasName(name).build();
        ReflectionTestUtils.setField(stock, "id", id);
        return stock;
    }
}
