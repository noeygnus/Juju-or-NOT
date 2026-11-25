package com.nhyh.joojoo.domain.portfolio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.portfolio.dto.HoldingListResponse;
import com.nhyh.joojoo.domain.portfolio.dto.HoldingListResponse.HoldingResponse;
import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import com.nhyh.joojoo.stock.service.GameQuote;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import java.math.BigDecimal;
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
class PortfolioQueryServiceTest {

    static final Long USER_ID = 7L;

    @Mock
    ActiveUserGuard activeUserGuard;

    @Mock
    HoldingRepository holdingRepository;

    @Mock
    StockRepository stockRepository;

    @Mock
    GameQuoteService gameQuoteService;

    @InjectMocks
    PortfolioQueryService portfolioQueryService;

    @Test
    @DisplayName("보유 종목을 현재가로 평가하고 평가금액 내림차순으로 정렬해 반환한다")
    void getHoldings_evaluatesAndSortsByEvaluationAmountDesc() {
        Stock samsung = createStock(1L, "005930", "삼성전자", "/images/stocks/005930.png");
        Stock skHynix = createStock(2L, "000660", "SK하이닉스", "/images/stocks/000660.png");
        // 평가금액이 더 작은 SK하이닉스를 앞에 두어, 서비스가 평가금액 내림차순으로 재정렬하는지 확인한다.
        given(holdingRepository.findByUserId(USER_ID)).willReturn(List.of(
                holding(USER_ID, 2L, 5L, 122_000L),
                holding(USER_ID, 1L, 10L, 63_000L)));
        given(stockRepository.findAllById(anyList())).willReturn(List.of(samsung, skHynix));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.of(quote(70_500)));
        given(gameQuoteService.currentQuote(2L)).willReturn(Optional.of(quote(135_700)));

        List<HoldingResponse> holdings = portfolioQueryService.getHoldings(USER_ID).holdings();

        assertThat(holdings).extracting(HoldingResponse::name)
                .containsExactly("삼성전자", "SK하이닉스");   // 평가금액 705,000 > 678,500

        HoldingResponse samsungRow = holdings.get(0);
        assertThat(samsungRow.stockId()).isEqualTo(1L);
        assertThat(samsungRow.logoUrl()).isEqualTo("/images/stocks/005930.png");
        assertThat(samsungRow.quantity()).isEqualTo(10L);
        assertThat(samsungRow.averagePrice()).isEqualTo(63_000L);
        assertThat(samsungRow.currentPrice()).isEqualTo(70_500L);
        assertThat(samsungRow.purchaseAmount()).isEqualTo(630_000L);   // 10 × 63,000
        assertThat(samsungRow.evaluationAmount()).isEqualTo(705_000L); // 10 × 70,500
        assertThat(samsungRow.evaluationPnl()).isEqualTo(75_000L);     // 705,000 − 630,000
        assertThat(samsungRow.evaluationReturnRate())
                .isEqualByComparingTo(new BigDecimal("11.90"));        // 75,000 / 630,000 × 100

        HoldingResponse skRow = holdings.get(1);
        assertThat(skRow.evaluationPnl()).isEqualTo(68_500L);
        assertThat(skRow.evaluationReturnRate())
                .isEqualByComparingTo(new BigDecimal("11.23"));        // 68,500 / 610,000 × 100
    }

    @Test
    @DisplayName("보유 수량이 0 이하인 종목은 제외하고, 시세도 조회하지 않는다")
    void getHoldings_excludesZeroQuantity() {
        Stock samsung = createStock(1L, "005930", "삼성전자", "/images/stocks/005930.png");
        given(holdingRepository.findByUserId(USER_ID)).willReturn(List.of(
                holding(USER_ID, 1L, 10L, 63_000L),
                holding(USER_ID, 3L, 0L, 50_000L)));   // 전량 매도된 종목
        given(stockRepository.findAllById(anyList())).willReturn(List.of(samsung));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.of(quote(70_500)));

        List<HoldingResponse> holdings = portfolioQueryService.getHoldings(USER_ID).holdings();

        assertThat(holdings).extracting(HoldingResponse::stockId).containsExactly(1L);
        then(gameQuoteService).should(never()).currentQuote(3L);
    }

    @Test
    @DisplayName("보유 종목이 없으면 빈 배열을 반환하고 시세·종목 조회를 하지 않는다")
    void getHoldings_empty_returnsEmptyList() {
        given(holdingRepository.findByUserId(USER_ID)).willReturn(List.of());

        List<HoldingResponse> holdings = portfolioQueryService.getHoldings(USER_ID).holdings();

        assertThat(holdings).isEmpty();
        then(stockRepository).should(never()).findAllById(any());
        then(gameQuoteService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("보유 종목의 게임 시세가 없으면 MARKET_DATA_NOT_FOUND 예외를 던진다")
    void getHoldings_marketDataNotFound() {
        Stock samsung = createStock(1L, "005930", "삼성전자", "/images/stocks/005930.png");
        given(holdingRepository.findByUserId(USER_ID))
                .willReturn(List.of(holding(USER_ID, 1L, 10L, 63_000L)));
        given(stockRepository.findAllById(anyList())).willReturn(List.of(samsung));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> portfolioQueryService.getHoldings(USER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.MARKET_DATA_NOT_FOUND);
    }

    @Test
    @DisplayName("비활성 사용자면 보유 조회 전에 USER_NOT_ACTIVE 예외를 던진다")
    void getHoldings_userNotActive() {
        given(activeUserGuard.requireActive(USER_ID))
                .willThrow(new CustomException(ErrorCode.USER_NOT_ACTIVE));

        assertThatThrownBy(() -> portfolioQueryService.getHoldings(USER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);
        then(holdingRepository).shouldHaveNoInteractions();
    }

    // ----- helpers -----

    private Stock createStock(Long id, String code, String name, String logoUrl) {
        Stock stock = Stock.builder().code(code).name(name).aliasName(name).logoUrl(logoUrl).build();
        ReflectionTestUtils.setField(stock, "id", id);
        return stock;
    }

    private Holding holding(Long userId, Long stockId, Long quantity, Long averagePrice) {
        return Holding.builder()
                .userId(userId)
                .stockId(stockId)
                .quantity(quantity)
                .averagePrice(averagePrice)
                .build();
    }

    /** 현재가만 의미 있는 시세. 나머지 시고저·거래량·전일종가는 보유 평가에 쓰이지 않는다. */
    private GameQuote quote(long currentPrice) {
        return new GameQuote(currentPrice, currentPrice, currentPrice, currentPrice, 0L, null);
    }
}
