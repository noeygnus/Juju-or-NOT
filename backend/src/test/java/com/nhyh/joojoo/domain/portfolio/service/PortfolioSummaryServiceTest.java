package com.nhyh.joojoo.domain.portfolio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.nhyh.joojoo.domain.portfolio.dto.AssetSummaryResponse;
import com.nhyh.joojoo.domain.ranking.repository.PortfolioDailySnapshotRepository;
import com.nhyh.joojoo.domain.ranking.service.UserPerformance;
import com.nhyh.joojoo.domain.ranking.service.UserPerformanceCalculator;
import com.nhyh.joojoo.domain.ranking.service.UserPerformanceCalculator.CumulativePerformance;
import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransactionType;
import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.MoneyTransactionRepository;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.service.GameQuote;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PortfolioSummaryServiceTest {

    static final Long USER_ID = 7L;
    static final LocalDate TRADING_DAY = LocalDate.of(2026, 9, 4);

    @Mock
    ActiveUserGuard activeUserGuard;
    @Mock
    WalletRepository walletRepository;
    @Mock
    HoldingRepository holdingRepository;
    @Mock
    GameQuoteService gameQuoteService;
    @Mock
    MoneyTransactionRepository moneyTransactionRepository;
    @Mock
    PortfolioDailySnapshotRepository snapshotRepository;
    @Mock
    UserPerformanceCalculator userPerformanceCalculator;
    @Mock
    GameClock gameClock;

    @InjectMocks
    PortfolioSummaryService portfolioSummaryService;

    // ----- getSummary: 총자산·주식 평가손익 + 누적 손익/수익률(6필드) -----

    @Test
    @DisplayName("현재가로 총자산·주식 평가손익을 산정하고, 누적 손익/수익률은 랭킹과 동일 계산기로 산출한다")
    void getSummary_livesEvaluation() {
        // 현금 3,200,000(게임 보상 적립분 포함). 보유: 삼성 10@63,000, SK 5@122,000, 전량매도된 종목(0주)
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(wallet(3_200_000L)));
        given(holdingRepository.findByUserId(USER_ID)).willReturn(List.of(
                holding(1L, 10L, 63_000L),
                holding(2L, 5L, 122_000L),
                holding(3L, 0L, 50_000L)));   // 0주 → 평가·시세 조회 제외
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.of(quote(70_500)));
        given(gameQuoteService.currentQuote(2L)).willReturn(Optional.of(quote(135_700)));
        // 총자산 4,583,500, 누적 유입 4,000,000 → 계산기가 누적 손익 583,500·수익률 14.5875(4자리)를 돌려준다.
        given(moneyTransactionRepository.sumByTypeAndUser(MoneyTransactionType.GAME_REWARD, USER_ID))
                .willReturn(4_000_000L);
        given(userPerformanceCalculator.computeCumulative(4_583_500L, 4_000_000L))
                .willReturn(new CumulativePerformance(583_500L, new BigDecimal("14.5875")));

        AssetSummaryResponse result = portfolioSummaryService.getSummary(USER_ID);

        // 매입 1,240,000 / 평가 1,383,500
        assertThat(result.availableCash()).isEqualTo(3_200_000L);
        assertThat(result.totalAsset()).isEqualTo(4_583_500L);          // 3,200,000 + 1,383,500
        assertThat(result.stockPnl()).isEqualTo(143_500L);              // 1,383,500 − 1,240,000
        assertThat(result.stockReturnRate())
                .isEqualByComparingTo(new BigDecimal("11.57"));         // 143,500 / 1,240,000 × 100
        // 누적 손익/수익률은 계산기 결과를 그대로(수익률은 2자리 반올림) 노출한다.
        assertThat(result.totalPnl()).isEqualTo(583_500L);
        assertThat(result.totalReturnRate())
                .isEqualByComparingTo(new BigDecimal("14.59"));         // 14.5875 → 2자리 반올림

        then(gameQuoteService).should().currentQuote(1L);
        then(gameQuoteService).should().currentQuote(2L);
        then(gameQuoteService).should(Mockito.never()).currentQuote(3L);
        // 일별 이력은 필요 없으므로 스냅샷은 건드리지 않는다(computeCumulative만 사용).
        then(snapshotRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("보유 종목이 없으면 주식 평가손익 0·수익률 0, 총자산=현금(시세 조회 없음), 누적 손익/수익률은 계산기 값")
    void getSummary_noHoldings() {
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(wallet(1_000_000L)));
        given(holdingRepository.findByUserId(USER_ID)).willReturn(List.of());
        // 보유 0이라도 매도 실현이익·보상이 현금에 남아 누적 성과는 존재할 수 있다(총자산 1,000,000, 유입 800,000).
        given(moneyTransactionRepository.sumByTypeAndUser(MoneyTransactionType.GAME_REWARD, USER_ID))
                .willReturn(800_000L);
        given(userPerformanceCalculator.computeCumulative(1_000_000L, 800_000L))
                .willReturn(new CumulativePerformance(200_000L, new BigDecimal("25.0000")));

        AssetSummaryResponse result = portfolioSummaryService.getSummary(USER_ID);

        assertThat(result.totalAsset()).isEqualTo(1_000_000L);
        assertThat(result.availableCash()).isEqualTo(1_000_000L);
        assertThat(result.stockPnl()).isZero();
        assertThat(result.stockReturnRate()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.totalPnl()).isEqualTo(200_000L);
        assertThat(result.totalReturnRate()).isEqualByComparingTo(new BigDecimal("25.00"));
        then(gameQuoteService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("보유 종목의 시세가 없으면 MARKET_DATA_NOT_FOUND 예외를 던진다")
    void getSummary_marketDataNotFound() {
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(wallet(1_000_000L)));
        given(holdingRepository.findByUserId(USER_ID)).willReturn(List.of(holding(1L, 10L, 63_000L)));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> portfolioSummaryService.getSummary(USER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.MARKET_DATA_NOT_FOUND);
    }

    @Test
    @DisplayName("비활성 사용자면 조회 전에 USER_NOT_ACTIVE 예외를 던진다")
    void getSummary_userNotActive() {
        given(activeUserGuard.requireActive(USER_ID))
                .willThrow(new CustomException(ErrorCode.USER_NOT_ACTIVE));

        assertThatThrownBy(() -> portfolioSummaryService.getSummary(USER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);
        then(walletRepository).shouldHaveNoInteractions();
    }

    // ----- getPerformance: 유저 단위 라이브 성과(프로필용, 누적 손익÷원금) -----

    @Test
    @DisplayName("게임보상 포함 현금+평가액을 총자산으로, 누적 유입액을 계산기에 넘겨 성과를 산출한다")
    void getPerformance_delegatesToCalculator() {
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(wallet(3_200_000L)));
        given(holdingRepository.findByUserId(USER_ID)).willReturn(List.of(
                holding(1L, 10L, 63_000L),
                holding(2L, 5L, 122_000L)));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.of(quote(70_500)));
        given(gameQuoteService.currentQuote(2L)).willReturn(Optional.of(quote(135_700)));
        given(moneyTransactionRepository.sumByTypeAndUser(MoneyTransactionType.GAME_REWARD, USER_ID))
                .willReturn(500_000L);
        given(gameClock.currentTradingDay()).willReturn(TRADING_DAY);
        given(snapshotRepository.findByUserIdOrderBySnapshotDateAsc(USER_ID)).willReturn(List.of());
        // 총자산 = 3,200,000 + 1,383,500 = 4,583,500, 누적 유입 500,000
        given(userPerformanceCalculator.compute(
                eq(USER_ID), eq(TRADING_DAY), eq(4_583_500L), eq(500_000L), anyList()))
                .willReturn(new UserPerformance(
                        4_583_500L, 45_678L, new BigDecimal("0.4267"),
                        1_234_567L, new BigDecimal("11.1149")));

        UserPerformance result = portfolioSummaryService.getPerformance(USER_ID);

        assertThat(result.totalAsset()).isEqualTo(4_583_500L);
        assertThat(result.totalPnl()).isEqualTo(1_234_567L);
        assertThat(result.dailyPnl()).isEqualTo(45_678L);
        // 계산기 원값(4자리) 그대로 반환한다. 화면 표기용 2자리 반올림은 응답 레이어의 책임.
        assertThat(result.totalReturnRate()).isEqualByComparingTo(new BigDecimal("11.1149"));
    }

    @Test
    @DisplayName("비활성 사용자면 성과 조회 전에 USER_NOT_ACTIVE 예외를 던진다")
    void getPerformance_userNotActive() {
        given(activeUserGuard.requireActive(USER_ID))
                .willThrow(new CustomException(ErrorCode.USER_NOT_ACTIVE));

        assertThatThrownBy(() -> portfolioSummaryService.getPerformance(USER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);
        then(walletRepository).shouldHaveNoInteractions();
        then(userPerformanceCalculator).shouldHaveNoInteractions();
    }

    // ----- helpers -----

    private Wallet wallet(long balance) {
        Wallet wallet = Wallet.createEmpty(USER_ID);
        wallet.deposit(balance);
        return wallet;
    }

    private Holding holding(Long stockId, Long quantity, Long averagePrice) {
        return Holding.builder()
                .userId(USER_ID).stockId(stockId)
                .quantity(quantity).averagePrice(averagePrice)
                .build();
    }

    private GameQuote quote(long currentPrice) {
        return new GameQuote(currentPrice, currentPrice, currentPrice, currentPrice, 0L, null);
    }
}
