package com.nhyh.joojoo.order.dto;

import static org.assertj.core.api.Assertions.assertThat;

import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.RejectReason;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.converter.MessageConverter;

/**
 * OrderResultEvent 의 전송 JSON 계약을 검증한다.
 *
 * <p>Boot 4 STOMP 기본 컨버터(Jackson 3 기반 JacksonJsonMessageConverter)로 직렬화하여,
 * NON_NULL 필드 생략과 OffsetDateTime(+09:00) 포맷이 스펙과 일치하는지 확인한다.
 */
class OrderResultEventSerializationTest {

    private static final String ORDER_ID = "550e8400-e29b-41d4-a716-446655440000";

    private final MessageConverter converter = new JacksonJsonMessageConverter();

    private String toJson(OrderResultEvent event) {
        Message<?> message = converter.toMessage(event, null);
        assertThat(message).isNotNull();
        return new String((byte[]) message.getPayload(), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("FILLED 이벤트는 executedPrice/executedAt 를 포함하고 reason 은 제외된다")
    void FILLED_직렬화() {
        OrderResultEvent event = OrderResultEvent.filled(
                UUID.fromString(ORDER_ID), 1L, OrderSide.BUY, 10L,
                82_100L, OffsetDateTime.parse("2026-09-03T14:32:01+09:00"));

        String json = toJson(event);

        assertThat(json).as("FILLED json=%s", json)
                .contains("\"orderId\":\"" + ORDER_ID + "\"")
                .contains("\"stockId\":1")
                .contains("\"side\":\"BUY\"")
                .contains("\"quantity\":10")
                .contains("\"status\":\"FILLED\"")
                .contains("\"executedPrice\":82100")
                .contains("\"executedAt\":\"2026-09-03T14:32:01+09:00\"")
                .doesNotContain("reason");
    }

    @Test
    @DisplayName("REJECTED 이벤트는 reason 을 포함하고 executedPrice/executedAt 은 제외된다")
    void REJECTED_직렬화() {
        OrderResultEvent event = OrderResultEvent.rejected(
                UUID.fromString(ORDER_ID), 1L, OrderSide.BUY, 10L, RejectReason.INSUFFICIENT_BALANCE);

        String json = toJson(event);

        assertThat(json).as("REJECTED json=%s", json)
                .contains("\"status\":\"REJECTED\"")
                .contains("\"reason\":\"INSUFFICIENT_BALANCE\"")
                .doesNotContain("executedPrice")
                .doesNotContain("executedAt");
    }
}
