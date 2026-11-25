package com.nhyh.joojoo.order.messaging;

import static org.mockito.BDDMockito.then;

import com.nhyh.joojoo.order.dto.OrderResultEvent;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.RejectReason;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class OrderResultPublisherTest {

    private static final UUID ORDER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private OrderResultPublisher publisher;

    @Test
    @DisplayName("FILLED 결과를 userId 개인 큐(/queue/orders)로 전송한다")
    void FILLED_전송() {
        OrderResultEvent event = OrderResultEvent.filled(
                ORDER_ID, 1L, OrderSide.BUY, 10L,
                82_100L, OffsetDateTime.parse("2026-09-03T14:32:01+09:00"));

        publisher.publish(123L, event);

        then(messagingTemplate).should().convertAndSendToUser("123", "/queue/orders", event);
    }

    @Test
    @DisplayName("REJECTED 결과도 해당 사용자 개인 큐로 전송한다")
    void REJECTED_전송() {
        OrderResultEvent event = OrderResultEvent.rejected(
                ORDER_ID, 1L, OrderSide.BUY, 10L, RejectReason.INSUFFICIENT_BALANCE);

        publisher.publish(456L, event);

        then(messagingTemplate).should().convertAndSendToUser("456", "/queue/orders", event);
    }
}
