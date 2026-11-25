package com.nhyh.joojoo.global.outbox;

import com.nhyh.joojoo.global.entity.CreatedOnlyBaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Kafka 로 보낼 메시지를 비즈니스 변경과 같은 트랜잭션에서 기록하는 Outbox 행.
 *
 * <p>기록 시점엔 미발행(publishedAt=null)이고, relay 가 Kafka 로 보낸 뒤 {@link #markPublished}로 표시한다.
 * 한 번 기록된 내용(타입·키·본문)은 바뀌지 않고 발행 시각만 채워진다.
 */
@Entity
@Table(name = "outbox_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxEvent extends CreatedOnlyBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "outbox_event_id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 30)
    private OutboxEventType eventType;

    @Column(name = "message_key", nullable = false, length = 100)
    private String messageKey;

    @Column(name = "payload", nullable = false, columnDefinition = "text")
    private String payload;

    @Column(name = "published_at")
    private Instant publishedAt;

    private OutboxEvent(OutboxEventType eventType, String messageKey, String payload) {
        this.eventType = eventType;
        this.messageKey = messageKey;
        this.payload = payload;
    }

    /** 미발행 상태의 Outbox 행을 만든다. 호출부 트랜잭션 안에서 저장해야 비즈니스 변경과 원자적으로 남는다. */
    public static OutboxEvent of(OutboxEventType eventType, String messageKey, String payload) {
        return new OutboxEvent(eventType, messageKey, payload);
    }

    /** Kafka 발행 완료를 표시한다. relay 가 브로커 저장 확인(ack) 후 호출한다. */
    public void markPublished(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }

    public boolean isPublished() {
        return publishedAt != null;
    }
}
