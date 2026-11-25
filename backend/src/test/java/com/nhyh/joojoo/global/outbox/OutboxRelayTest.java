package com.nhyh.joojoo.global.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.global.kafka.KafkaTopicProperties;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;

class OutboxRelayTest {

    private static final int BATCH_SIZE = 100;

    private OutboxEventRepository outboxEventRepository;
    private KafkaTemplate<String, String> kafkaTemplate;
    private OutboxRelay outboxRelay;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        outboxEventRepository = mock(OutboxEventRepository.class);
        kafkaTemplate = mock(KafkaTemplate.class);
        outboxRelay = new OutboxRelay(outboxEventRepository, kafkaTemplate,
                new KafkaTopicProperties("stg.", 3, 3),
                new OutboxRelayProperties(true, Duration.ofSeconds(1), BATCH_SIZE, Duration.ofSeconds(1)));
    }

    private OutboxEvent event(long id, String key, String payload) {
        OutboxEvent event = OutboxEvent.of(OutboxEventType.ORDER_ACCEPTED, key, payload);
        ReflectionTestUtils.setField(event, "id", id);
        return event;
    }

    private CompletableFuture<SendResult<String, String>> acked() {
        return CompletableFuture.completedFuture(null);
    }

    private CompletableFuture<SendResult<String, String>> failed() {
        return CompletableFuture.failedFuture(new RuntimeException("broker unavailable"));
    }

    @Test
    @DisplayName("미발행 행을 환경 prefix 토픽에 key/payload 그대로 보내고, ack 받은 행을 발행 완료로 표시한다")
    void 발행_후_완료_표시() {
        OutboxEvent first = event(1L, "42", "order-1");
        OutboxEvent second = event(2L, "7", "order-2");
        given(outboxEventRepository.findUnpublishedForUpdate(BATCH_SIZE)).willReturn(List.of(first, second));
        given(kafkaTemplate.send("stg.order.accepted", "42", "order-1")).willReturn(acked());
        given(kafkaTemplate.send("stg.order.accepted", "7", "order-2")).willReturn(acked());

        int published = outboxRelay.relayBatch();

        assertThat(published).isEqualTo(2);
        assertThat(first.isPublished()).isTrue();
        assertThat(second.isPublished()).isTrue();
    }

    @Test
    @DisplayName("발행에 실패하면 거기서 멈추고, 실패 행과 그 뒤 행은 미발행으로 남긴다(순서 유지)")
    void 실패_지점에서_중단() {
        OutboxEvent first = event(1L, "42", "order-1");
        OutboxEvent second = event(2L, "42", "order-2");
        OutboxEvent third = event(3L, "42", "order-3");
        given(outboxEventRepository.findUnpublishedForUpdate(BATCH_SIZE))
                .willReturn(List.of(first, second, third));
        given(kafkaTemplate.send("stg.order.accepted", "42", "order-1")).willReturn(acked());
        given(kafkaTemplate.send("stg.order.accepted", "42", "order-2")).willReturn(failed());

        int published = outboxRelay.relayBatch();

        assertThat(published).isEqualTo(1);
        assertThat(first.isPublished()).isTrue();
        assertThat(second.isPublished()).isFalse();
        assertThat(third.isPublished()).isFalse();
        then(kafkaTemplate).should(never()).send("stg.order.accepted", "42", "order-3");
    }

    @Test
    @DisplayName("브로커에 닿지 않아 send 가 즉시 예외를 던져도, 앞서 ack 받은 행은 발행 완료로 유지한다")
    void send_동기_예외() {
        OutboxEvent first = event(1L, "42", "order-1");
        OutboxEvent second = event(2L, "42", "order-2");
        given(outboxEventRepository.findUnpublishedForUpdate(BATCH_SIZE)).willReturn(List.of(first, second));
        given(kafkaTemplate.send("stg.order.accepted", "42", "order-1")).willReturn(acked());
        given(kafkaTemplate.send("stg.order.accepted", "42", "order-2"))
                .willThrow(new KafkaException("Send failed"));

        int published = outboxRelay.relayBatch();   // 예외가 밖으로 나오면 배치 트랜잭션이 롤백되어 first 까지 되돌아간다

        assertThat(published).isEqualTo(1);
        assertThat(first.isPublished()).isTrue();
        assertThat(second.isPublished()).isFalse();
    }

    @Test
    @DisplayName("ack 가 제한 시간 안에 오지 않으면 실패로 보고 미발행으로 남긴다")
    void ack_타임아웃() {
        OutboxEvent first = event(1L, "42", "order-1");
        given(outboxEventRepository.findUnpublishedForUpdate(BATCH_SIZE)).willReturn(List.of(first));
        given(kafkaTemplate.send("stg.order.accepted", "42", "order-1")).willReturn(new CompletableFuture<>());

        int published = outboxRelay.relayBatch();

        assertThat(published).isZero();
        assertThat(first.isPublished()).isFalse();
    }

    @Test
    @DisplayName("미발행 행이 없으면 아무것도 보내지 않는다")
    void 미발행_없음() {
        given(outboxEventRepository.findUnpublishedForUpdate(BATCH_SIZE)).willReturn(List.of());

        assertThat(outboxRelay.relayBatch()).isZero();
        then(kafkaTemplate).should(never()).send(anyString(), anyString(), anyString());
    }
}
