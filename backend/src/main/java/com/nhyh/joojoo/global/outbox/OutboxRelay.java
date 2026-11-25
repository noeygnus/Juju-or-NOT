package com.nhyh.joojoo.global.outbox;

import com.nhyh.joojoo.global.kafka.KafkaTopicProperties;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 미발행 Outbox 행을 Kafka 로 발행하고 발행 완료를 표시한다. (한 번 호출 = 한 배치 = 한 트랜잭션)
 *
 * <p><b>순서·유실</b>: 행을 id 순으로 하나씩 보내고 브로커 저장 확인(ack)을 받은 행만 발행 완료로 표시한다.
 * 도중에 실패하면 거기서 멈추고 나머지는 미발행으로 남겨 다음 배치에서 다시 보낸다 — 앞 행을 건너뛰고 뒤 행을
 * 먼저 보내지 않으므로 같은 키의 순서가 유지된다. ack 후 표시 전에 죽으면 같은 행이 다시 발행될 수 있으나
 * (at-least-once), 컨슈머가 주문 행 락 + 상태 가드로 멱등 처리한다.
 *
 * <p><b>다중 인스턴스</b>: {@link OutboxEventRepository#findUnpublishedForUpdate}가 SKIP LOCKED 로 행을 나눠
 * 가지므로 Blue-Green 전환 중 신·구 relay 가 함께 돌아도 같은 행을 동시에 발행하지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelay {

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final KafkaTopicProperties topics;
    private final OutboxRelayProperties properties;

    /**
     * 한 배치를 발행한다. 행 락은 이 트랜잭션이 끝날 때(발행 완료 표시 커밋과 함께) 풀린다.
     *
     * @return 발행 완료로 표시한 행 수. batchSize 와 같으면 아직 남은 행이 있을 수 있다
     */
    @Transactional
    public int relayBatch() {
        List<OutboxEvent> events = outboxEventRepository.findUnpublishedForUpdate(properties.batchSize());
        int published = 0;
        for (OutboxEvent event : events) {
            if (!send(event)) {
                break;   // 순서 유지: 실패 지점 이후는 다음 배치에서 이어 보낸다.
            }
            event.markPublished(Instant.now());
            published++;
        }
        return published;
    }

    /**
     * 브로커 ack 까지 기다린다. 실패·타임아웃이면 false (행은 미발행으로 남는다).
     *
     * <p>브로커에 닿지 않으면 send() 자체가 max.block.ms 뒤 KafkaException 을 동기로 던진다(future 로 오지 않음).
     * 이것도 같은 실패로 처리해야 한다 — 밖으로 던지면 배치 트랜잭션이 롤백되어, 이미 ack 받은 앞 행들까지
     * 미발행으로 되돌아가 불필요하게 재발행된다.
     */
    private boolean send(OutboxEvent event) {
        String topic = topics.topicFor(event.getEventType());
        try {
            kafkaTemplate.send(topic, event.getMessageKey(), event.getPayload())
                    .get(properties.sendTimeout().toMillis(), TimeUnit.MILLISECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();   // 종료 신호를 보존해 relay 루프가 멈추게 한다.
            return false;
        } catch (ExecutionException | TimeoutException | KafkaException e) {
            // 스택은 spring-kafka 의 LoggingProducerListener 가 이미 남기므로, 브로커 장애 중 5초마다 중복되지 않게 원인만 적는다.
            log.warn("Outbox publish failed, will retry: id={}, type={}, topic={}, cause={}",
                    event.getId(), event.getEventType(), topic, e.toString());
            return false;
        }
    }
}
