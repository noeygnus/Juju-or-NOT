package com.nhyh.joojoo.domain.portfolio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.nhyh.joojoo.domain.portfolio.dto.TransactionListResponse;
import com.nhyh.joojoo.domain.portfolio.dto.TransactionListResponse.TransactionResponse;
import com.nhyh.joojoo.domain.portfolio.dto.TransactionType;
import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransaction;
import com.nhyh.joojoo.domain.wallet.repository.MoneyTransactionRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.Trade;
import com.nhyh.joojoo.order.repository.TradeRepository;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PortfolioQueryServiceTransactionsTest {

    static final Long USER_ID = 7L;
    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Mock
    ActiveUserGuard activeUserGuard;
    @Mock
    HoldingRepository holdingRepository;
    @Mock
    StockRepository stockRepository;
    @Mock
    GameQuoteService gameQuoteService;
    @Mock
    TradeRepository tradeRepository;
    @Mock
    MoneyTransactionRepository moneyTransactionRepository;
    @Mock
    GameClock gameClock;

    @InjectMocks
    PortfolioQueryService portfolioQueryService;

    @Test
    @DisplayName("체결과 게임 보상을 발생 시각 내림차순으로 병합하고 유형별로 필드를 매핑한다")
    void getTransactions_mergesAndMapsByType() {
        givenSeoulClock();
        // 시각: BUY 14:32 > REWARD 13:10 > SELL 11:05 → 최신순으로 재정렬되는지 확인
        given(tradeRepository.findByUserId(USER_ID)).willReturn(List.of(
                trade(103L, 2L, OrderSide.SELL, 3L, 188_000L, at(11, 5, 20)),
                trade(101L, 1L, OrderSide.BUY, 10L, 82_100L, at(14, 32, 10))));
        given(moneyTransactionRepository.findUserGameRewards(USER_ID)).willReturn(List.of(
                reward(102L, 30_000L, at(13, 10, 0))));
        given(stockRepository.findAllById(anyList())).willReturn(List.of(stock(1L, "삼성전자"), stock(2L, "NAVER")));

        TransactionListResponse result = portfolioQueryService.getTransactions(USER_ID, null, 0, 20);

        List<TransactionResponse> txs = result.transactions();
        assertThat(txs).extracting(TransactionResponse::transactionId)
                .containsExactly("TRADE-101", "REWARD-102", "TRADE-103");

        TransactionResponse buy = txs.get(0);
        assertThat(buy.type()).isEqualTo(TransactionType.BUY);
        assertThat(buy.stockId()).isEqualTo(1L);
        assertThat(buy.stockName()).isEqualTo("삼성전자");
        assertThat(buy.executedPrice()).isEqualTo(82_100L);
        assertThat(buy.quantity()).isEqualTo(10L);
        assertThat(buy.transactionAmount()).isEqualTo(821_000L);   // 82,100 × 10
        assertThat(buy.rewardAmount()).isNull();
        // KST(+09:00) 오프셋으로 직렬화되는지
        assertThat(buy.occurredAt().getOffset()).isEqualTo(ZoneOffset.of("+09:00"));
        assertThat(buy.occurredAt()).isEqualTo(at(14, 32, 10).atZone(SEOUL).toOffsetDateTime());

        TransactionResponse rewardRow = txs.get(1);
        assertThat(rewardRow.type()).isEqualTo(TransactionType.GAME_REWARD);
        assertThat(rewardRow.rewardAmount()).isEqualTo(30_000L);
        assertThat(rewardRow.stockId()).isNull();
        assertThat(rewardRow.stockName()).isNull();
        assertThat(rewardRow.executedPrice()).isNull();
        assertThat(rewardRow.quantity()).isNull();
        assertThat(rewardRow.transactionAmount()).isNull();

        TransactionResponse sell = txs.get(2);
        assertThat(sell.type()).isEqualTo(TransactionType.SELL);
        assertThat(sell.stockName()).isEqualTo("NAVER");
        assertThat(sell.transactionAmount()).isEqualTo(564_000L);   // 188,000 × 3

        assertThat(result.totalElements()).isEqualTo(3);
        assertThat(result.totalPages()).isEqualTo(1);
    }

    @Test
    @DisplayName("date가 있으면 게임 거래일 [D 09:00, D+1 09:00) 구간으로 조회한다")
    void getTransactions_withDate_usesTradingDayWindow() {
        givenSeoulClock();
        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);

        portfolioQueryService.getTransactions(USER_ID, LocalDate.of(2026, 9, 4), 0, 20);

        then(tradeRepository).should().findUserTradesBetween(eq(USER_ID), from.capture(), to.capture());
        assertThat(from.getValue())
                .isEqualTo(ZonedDateTime.of(2026, 9, 4, 9, 0, 0, 0, SEOUL).toInstant());
        assertThat(to.getValue())
                .isEqualTo(ZonedDateTime.of(2026, 9, 5, 9, 0, 0, 0, SEOUL).toInstant());
    }

    @Test
    @DisplayName("date가 없으면 시각 조건 없는 전체 기간 전용 쿼리로 조회한다(null 파라미터 미사용)")
    void getTransactions_withoutDate_queriesAllTime() {
        givenSeoulClock();

        portfolioQueryService.getTransactions(USER_ID, null, 0, 20);

        // 전체 조회는 null Instant 를 조건부 쿼리에 넘기지 않고 시각 조건 없는 전용 메서드를 써야 한다.
        // (null 을 (:from is null ...) 쿼리로 넘기면 PostgreSQL 타입 추론 실패로 500 이 났었다)
        then(tradeRepository).should().findByUserId(USER_ID);
        then(moneyTransactionRepository).should().findUserGameRewards(USER_ID);
        then(tradeRepository).should(org.mockito.BDDMockito.never())
                .findUserTradesBetween(any(), any(), any());
    }

    @Test
    @DisplayName("두 소스 합산 기준으로 페이징한다 (page=1, size=2 → 마지막 1건)")
    void getTransactions_paginatesAcrossBothSources() {
        givenSeoulClock();
        given(tradeRepository.findByUserId(USER_ID)).willReturn(List.of(
                trade(103L, 2L, OrderSide.SELL, 3L, 188_000L, at(11, 5, 20)),
                trade(101L, 1L, OrderSide.BUY, 10L, 82_100L, at(14, 32, 10))));
        given(moneyTransactionRepository.findUserGameRewards(USER_ID)).willReturn(List.of(
                reward(102L, 30_000L, at(13, 10, 0))));
        given(stockRepository.findAllById(anyList())).willReturn(List.of(stock(1L, "삼성전자"), stock(2L, "NAVER")));

        TransactionListResponse result = portfolioQueryService.getTransactions(USER_ID, null, 1, 2);

        assertThat(result.transactions()).extracting(TransactionResponse::transactionId)
                .containsExactly("TRADE-103");   // 최신순 3건 중 세 번째(가장 오래된) 건
        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(2);
        assertThat(result.totalElements()).isEqualTo(3);
        assertThat(result.totalPages()).isEqualTo(2);
    }

    @Test
    @DisplayName("내역이 없으면 빈 배열과 totalPages/totalElements 0을 반환한다")
    void getTransactions_empty() {
        givenSeoulClock();

        TransactionListResponse result = portfolioQueryService.getTransactions(USER_ID, null, 0, 20);

        assertThat(result.transactions()).isEmpty();
        assertThat(result.totalElements()).isZero();
        assertThat(result.totalPages()).isZero();
    }

    @Test
    @DisplayName("비활성 사용자면 조회 전에 USER_NOT_ACTIVE 예외를 던진다")
    void getTransactions_userNotActive() {
        given(activeUserGuard.requireActive(USER_ID))
                .willThrow(new CustomException(ErrorCode.USER_NOT_ACTIVE));

        assertThatThrownBy(() -> portfolioQueryService.getTransactions(USER_ID, null, 0, 20))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);
        then(tradeRepository).shouldHaveNoInteractions();
        then(moneyTransactionRepository).shouldHaveNoInteractions();
    }

    // ----- helpers -----

    private void givenSeoulClock() {
        given(gameClock.now()).willReturn(ZonedDateTime.of(2026, 9, 4, 10, 0, 0, 0, SEOUL));
    }

    private Trade trade(long id, Long stockId, OrderSide side, long qty, long price, Instant tradedAt) {
        Trade trade = Trade.of(UUID.randomUUID(), USER_ID, stockId, side, qty, price, tradedAt);
        ReflectionTestUtils.setField(trade, "id", id);
        return trade;
    }

    private MoneyTransaction reward(long id, long amount, Instant transactedAt) {
        MoneyTransaction reward = MoneyTransaction.gameReward(UUID.randomUUID(), USER_ID, amount, 0L, transactedAt);
        ReflectionTestUtils.setField(reward, "id", id);
        return reward;
    }

    private Stock stock(long id, String name) {
        Stock stock = Stock.builder().code(String.valueOf(id)).name(name).aliasName(name).build();
        ReflectionTestUtils.setField(stock, "id", id);
        return stock;
    }

    private Instant at(int hour, int minute, int second) {
        return ZonedDateTime.of(2026, 9, 4, hour, minute, second, 0, SEOUL).toInstant();
    }
}
