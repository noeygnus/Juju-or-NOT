package com.nhyh.joojoo.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.nhyh.joojoo.order.dto.PendingOrderResponse;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.repository.OrderRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LimitOrderQueryServiceTest {

    private static final long USER_ID = 1L;
    private static final long STOCK_ID = 7L;
    private static final UUID ORDER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final Instant EXPIRES_AT = Instant.parse("2026-09-03T09:00:00Z");

    @Mock
    private OrderRepository orderRepository;

    @InjectMocks
    private LimitOrderQueryService queryService;

    @Test
    @DisplayName("사용자의 PENDING 예약을 조회해 지정가·수량·유효기간을 담아 반환한다")
    void 예약목록_매핑() {
        Order order = Order.acceptLimit(ORDER_ID, USER_ID, STOCK_ID, OrderSide.BUY,
                10L, 82_100L, 80_000L, EXPIRES_AT);
        given(orderRepository.findByUserIdAndStatusOrderByCreatedAtDesc(USER_ID, OrderStatus.PENDING))
                .willReturn(List.of(order));

        List<PendingOrderResponse> result = queryService.pendingOrders(USER_ID);

        assertThat(result).hasSize(1);
        PendingOrderResponse r = result.get(0);
        assertThat(r.orderId()).isEqualTo(ORDER_ID.toString());
        assertThat(r.stockId()).isEqualTo(STOCK_ID);
        assertThat(r.side()).isEqualTo("BUY");
        assertThat(r.orderType()).isEqualTo("LIMIT");
        assertThat(r.quantity()).isEqualTo(10L);
        assertThat(r.limitPrice()).isEqualTo(80_000L);
        assertThat(r.expiresAt()).isEqualTo(EXPIRES_AT);
    }

    @Test
    @DisplayName("미체결 예약이 없으면 빈 목록을 반환한다")
    void 예약없음_빈목록() {
        given(orderRepository.findByUserIdAndStatusOrderByCreatedAtDesc(USER_ID, OrderStatus.PENDING))
                .willReturn(List.of());

        assertThat(queryService.pendingOrders(USER_ID)).isEmpty();
    }
}
