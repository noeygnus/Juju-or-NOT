package com.nhyh.joojoo.order.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.portfolio.messaging.PortfolioRealtimePublisher;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.order.service.LimitOrderLifecycleService;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LimitOrderExpirySchedulerTest {

    private static final long USER_ID = 1L;
    private static final long STOCK_ID = 1L;
    private static final UUID ORDER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final ZonedDateTime NOW =
            OffsetDateTime.parse("2026-09-03T18:00:05+09:00").toZonedDateTime();

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private LimitOrderLifecycleService limitOrderLifecycleService;
    @Mock
    private GameClock gameClock;
    @Mock
    private EngineLeadership leadership;
    @Mock
    private PortfolioRealtimePublisher portfolioRealtimePublisher;

    @InjectMocks
    private LimitOrderExpiryScheduler scheduler;

    private Order pendingLimit() {
        return Order.acceptLimit(ORDER_ID, USER_ID, STOCK_ID, OrderSide.BUY, 10L, 82_100L, 80_000L, NOW.toInstant());
    }

    @Test
    @DisplayName("리더가 아니면 만료 처리하지 않는다")
    void 비리더_스킵() {
        given(leadership.isLeader()).willReturn(false);

        scheduler.expireDue();

        then(orderRepository).should(never()).findByStatusAndExpiresAtLessThanEqual(any(), any());
        then(limitOrderLifecycleService).should(never()).expire(any());
    }

    @Test
    @DisplayName("리더면 유효기간 지난 예약을 만료하고 자산 현황을 발행한다")
    void 리더_만료_발행() {
        given(leadership.isLeader()).willReturn(true);
        given(gameClock.now()).willReturn(NOW);
        given(orderRepository.findByStatusAndExpiresAtLessThanEqual(eq(OrderStatus.PENDING), any(Instant.class)))
                .willReturn(List.of(pendingLimit()));
        given(limitOrderLifecycleService.expire(ORDER_ID)).willReturn(USER_ID);

        scheduler.expireDue();

        then(limitOrderLifecycleService).should().expire(ORDER_ID);
        then(portfolioRealtimePublisher).should().publish(USER_ID);
    }

    @Test
    @DisplayName("만료가 스킵되면(null) 자산 현황을 발행하지 않는다")
    void 만료_스킵_미발행() {
        given(leadership.isLeader()).willReturn(true);
        given(gameClock.now()).willReturn(NOW);
        given(orderRepository.findByStatusAndExpiresAtLessThanEqual(eq(OrderStatus.PENDING), any(Instant.class)))
                .willReturn(List.of(pendingLimit()));
        given(limitOrderLifecycleService.expire(ORDER_ID)).willReturn(null);

        scheduler.expireDue();

        then(portfolioRealtimePublisher).should(never()).publish(any());
    }
}
