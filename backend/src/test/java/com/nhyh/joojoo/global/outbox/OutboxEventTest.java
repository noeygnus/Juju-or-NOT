package com.nhyh.joojoo.global.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OutboxEventTest {

    @Test
    @DisplayName("새로 만든 Outbox 행은 미발행 상태다")
    void 생성_시_미발행() {
        OutboxEvent event = OutboxEvent.of(OutboxEventType.ORDER_ACCEPTED, "42", "order-id");

        assertThat(event.getEventType()).isEqualTo(OutboxEventType.ORDER_ACCEPTED);
        assertThat(event.getMessageKey()).isEqualTo("42");
        assertThat(event.getPayload()).isEqualTo("order-id");
        assertThat(event.isPublished()).isFalse();
    }

    @Test
    @DisplayName("발행 완료를 표시하면 발행 시각이 채워진다")
    void 발행_완료_표시() {
        OutboxEvent event = OutboxEvent.of(OutboxEventType.ORDER_ACCEPTED, "42", "order-id");
        Instant now = Instant.parse("2026-09-25T01:00:00Z");

        event.markPublished(now);

        assertThat(event.isPublished()).isTrue();
        assertThat(event.getPublishedAt()).isEqualTo(now);
    }
}
