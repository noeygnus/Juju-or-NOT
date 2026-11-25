package com.nhyh.joojoo.order.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import com.nhyh.joojoo.global.outbox.OutboxEvent;
import com.nhyh.joojoo.global.outbox.OutboxEventRepository;
import com.nhyh.joojoo.global.outbox.OutboxEventType;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class OrderFilledOutboxWriterTest {

    private static final UUID ORDER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final Instant EXECUTED_AT = Instant.parse("2026-09-03T05:32:01Z");

    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private OutboxEventRepository outboxEventRepository;
    private OrderFilledOutboxWriter writer;

    @BeforeEach
    void setUp() {
        outboxEventRepository = mock(OutboxEventRepository.class);
        writer = new OrderFilledOutboxWriter(outboxEventRepository, objectMapper);
    }

    @Test
    @DisplayName("체결을 ORDER_FILLED(key=stockId, payload=체결 내역 JSON)로 미발행 기록한다")
    void 체결_기록() {
        Order order = Order.accept(ORDER_ID, 7L, 3L, OrderSide.SELL, 10L, 80_000L);   // 접수 스냅샷가 80,000

        writer.record(order, 82_100L, EXECUTED_AT);                                  // 실제 체결가 82,100

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        then(outboxEventRepository).should().save(captor.capture());
        OutboxEvent event = captor.getValue();
        assertThat(event.getEventType()).isEqualTo(OutboxEventType.ORDER_FILLED);
        assertThat(event.getMessageKey()).isEqualTo("3");   // stockId
        assertThat(event.isPublished()).isFalse();

        // 컨슈머가 읽을 형태 그대로 되살아나는지(필드 이름·타입이 계약) 확인한다.
        OrderFilledMessage message = objectMapper.readValue(event.getPayload(), OrderFilledMessage.class);
        assertThat(message).isEqualTo(
                new OrderFilledMessage(ORDER_ID, 3L, OrderSide.SELL, 10L, 82_100L, EXECUTED_AT));
    }

    @Test
    @DisplayName("체결 시각은 ISO-8601 문자열로 직렬화된다(숫자 타임스탬프 아님)")
    void 체결시각_ISO_문자열() {
        writer.record(Order.accept(ORDER_ID, 7L, 3L, OrderSide.BUY, 1L, 1_000L), 1_000L, EXECUTED_AT);

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        then(outboxEventRepository).should().save(captor.capture());
        assertThat(captor.getValue().getPayload()).contains("\"executedAt\":\"2026-09-03T05:32:01Z\"");
    }
}
