package com.nhyh.joojoo.order.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.portfolio.messaging.PortfolioRealtimePublisher;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.dto.OrderResultEvent;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.messaging.OrderResultPublisher;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.order.service.OrderSettlementService;
import com.nhyh.joojoo.order.service.SettlementOutcome;
import com.nhyh.joojoo.stock.service.GameQuote;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LimitOrderMatcherTest {

    private static final long USER_ID = 1L;
    private static final long STOCK_ID = 1L;
    private static final UUID ORDER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final long PRICE = 82_100L;
    private static final long QTY = 10L;
    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 10, 1, 13, 0, 0, 0, ZoneId.of("Asia/Seoul"));

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderSettlementService orderSettlementService;
    @Mock
    private GameQuoteService gameQuoteService;
    @Mock
    private GameClock gameClock;
    @Mock
    private EngineLeadership leadership;
    @Mock
    private OrderResultPublisher orderResultPublisher;
    @Mock
    private PortfolioRealtimePublisher portfolioRealtimePublisher;

    @InjectMocks
    private LimitOrderMatcher matcher;

    private Order limitOrder(OrderSide side, long limitPrice) {
        return limitOrder(side, limitPrice, NOW.plusHours(1).toInstant());   // 아직 유효
    }

    private Order limitOrder(OrderSide side, long limitPrice, Instant expiresAt) {
        return Order.acceptLimit(ORDER_ID, USER_ID, STOCK_ID, side, QTY, PRICE, limitPrice, expiresAt);
    }

    private Optional<GameQuote> quote(long price) {
        return Optional.of(new GameQuote(price, price, price, price, 0L, null));
    }

    private SettlementOutcome filledOutcome() {
        return new SettlementOutcome(USER_ID, OrderResultEvent.filled(
                ORDER_ID, STOCK_ID, OrderSide.BUY, QTY, PRICE, OffsetDateTime.now()));
    }

    @Test
    @DisplayName("리더가 아니면 매칭하지 않는다")
    void 비리더_스킵() {
        given(leadership.isLeader()).willReturn(false);

        matcher.match();

        then(orderRepository).should(never()).findByStatus(any());
        then(orderSettlementService).should(never()).settle(any());
    }

    @Test
    @DisplayName("폐장 중이면 매칭하지 않는다")
    void 폐장_스킵() {
        given(leadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(false);

        matcher.match();

        then(orderRepository).should(never()).findByStatus(any());
        then(orderSettlementService).should(never()).settle(any());
    }

    @Test
    @DisplayName("crossing 을 만족하면 settle 로 체결하고 결과·자산현황을 발행한다")
    void crossing_충족_체결발행() {
        given(leadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(true);
        given(gameClock.now()).willReturn(NOW);
        given(orderRepository.findByStatus(OrderStatus.PENDING))
                .willReturn(List.of(limitOrder(OrderSide.BUY, 90_000L)));   // 현재가 82,100 ≤ 90,000
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(orderSettlementService.settle(ORDER_ID)).willReturn(filledOutcome());

        matcher.match();

        then(orderSettlementService).should().settle(ORDER_ID);
        then(orderResultPublisher).should().publish(eq(USER_ID), any(OrderResultEvent.class));
        then(portfolioRealtimePublisher).should().publish(USER_ID);
    }

    @Test
    @DisplayName("crossing 을 만족하지 않으면 settle 을 호출하지 않는다")
    void crossing_미충족_스킵() {
        given(leadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(true);
        given(gameClock.now()).willReturn(NOW);
        given(orderRepository.findByStatus(OrderStatus.PENDING))
                .willReturn(List.of(limitOrder(OrderSide.BUY, 80_000L)));   // 현재가 82,100 > 80,000
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));

        matcher.match();

        then(orderSettlementService).should(never()).settle(any());
        then(orderResultPublisher).should(never()).publish(any(), any());
    }

    @Test
    @DisplayName("settle 이 null(되돌아감/이미처리)이면 발행하지 않는다")
    void settle_null_발행안함() {
        given(leadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(true);
        given(gameClock.now()).willReturn(NOW);
        given(orderRepository.findByStatus(OrderStatus.PENDING))
                .willReturn(List.of(limitOrder(OrderSide.BUY, 90_000L)));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(orderSettlementService.settle(ORDER_ID)).willReturn(null);

        matcher.match();

        then(orderResultPublisher).should(never()).publish(any(), any());
        then(portfolioRealtimePublisher).should(never()).publish(any());
    }

    @Test
    @DisplayName("유효기간이 지난 예약은 crossing 을 만족해도 체결하지 않는다(24시간 장 마감 직후 sweeper 전)")
    void 만료된_예약_스킵() {
        given(leadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(true);
        given(gameClock.now()).willReturn(NOW);
        given(orderRepository.findByStatus(OrderStatus.PENDING))
                .willReturn(List.of(limitOrder(OrderSide.BUY, 90_000L, NOW.toInstant())));   // 만료 시각 == 지금

        matcher.match();

        then(gameQuoteService).should(never()).currentQuote(anyLong());
        then(orderSettlementService).should(never()).settle(any());
    }
}
