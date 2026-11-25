package com.nhyh.joojoo.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.global.outbox.OutboxEvent;
import com.nhyh.joojoo.global.outbox.OutboxEventRepository;
import com.nhyh.joojoo.global.outbox.OutboxEventType;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.repository.OrderRepository;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * 시장가 주문 INSERT 와 함께 체결 요청이 outbox 에 기록되는지 검증한다.
 * 트랜잭션 원자성(주문·outbox 동시 커밋/롤백)은 같은 @Transactional 메서드 안의 저장이라는 구조로 보장된다.
 */
@ExtendWith(MockitoExtension.class)
class OrderWriterTest {

    private static final long USER_ID = 42L;
    private static final long STOCK_ID = 1L;
    private static final UUID ORDER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OutboxEventRepository outboxEventRepository;

    @InjectMocks
    private OrderWriter orderWriter;

    private Order marketOrder() {
        return Order.accept(ORDER_ID, USER_ID, STOCK_ID, OrderSide.BUY, 10L, 82_100L);
    }

    @Test
    @DisplayName("주문을 저장하면 체결 요청(key=userId, payload=orderId)을 outbox 에 미발행 상태로 기록한다")
    void 주문_저장_시_outbox_기록() {
        orderWriter.insert(marketOrder());

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        then(outboxEventRepository).should().save(captor.capture());
        OutboxEvent event = captor.getValue();
        assertThat(event.getEventType()).isEqualTo(OutboxEventType.ORDER_ACCEPTED);
        assertThat(event.getMessageKey()).isEqualTo("42");
        assertThat(event.getPayload()).isEqualTo(ORDER_ID.toString());
        assertThat(event.isPublished()).isFalse();
    }

    @Test
    @DisplayName("중복 PK 로 주문 저장이 실패하면 outbox 도 기록하지 않는다")
    void 중복_주문은_outbox_미기록() {
        given(orderRepository.saveAndFlush(any(Order.class)))
                .willThrow(new DataIntegrityViolationException("duplicate key"));

        assertThatThrownBy(() -> orderWriter.insert(marketOrder()))
                .isInstanceOf(DataIntegrityViolationException.class);

        then(outboxEventRepository).should(never()).save(any());
    }
}
