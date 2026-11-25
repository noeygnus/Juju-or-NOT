package com.nhyh.joojoo.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.nhyh.joojoo.global.kafka.KafkaRetryProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.util.backoff.BackOffExecution;

class KafkaErrorHandlingConfigTest {

    @Test
    @DisplayName("반송은 원본 토픽의 .DLT 같은 파티션으로 간다(환경 prefix 유지)")
    void 반송_목적지() {
        ConsumerRecord<String, String> record = new ConsumerRecord<>("stg.order.accepted", 2, 41L, "7", "order-id");

        TopicPartition destination = KafkaErrorHandlingConfig.dltDestination(record, new RuntimeException());

        assertThat(destination).isEqualTo(new TopicPartition("stg.order.accepted.DLT", 2));
    }

    @Test
    @DisplayName("재시도 간격은 0.5 → 1 → 2 → 4 → 5초로 늘고, 5회 뒤에는 멈춘다(→ 반송)")
    void 재시도_간격() {
        BackOffExecution execution = KafkaErrorHandlingConfig.backOff(
                new KafkaRetryProperties(Duration.ofMillis(500), 2.0, Duration.ofSeconds(5), 5)).start();

        List<Long> intervals = new ArrayList<>();
        long next;
        while ((next = execution.nextBackOff()) != BackOffExecution.STOP) {
            intervals.add(next);
        }

        assertThat(intervals).containsExactly(500L, 1_000L, 2_000L, 4_000L, 5_000L);
        assertThat(intervals.stream().mapToLong(Long::longValue).sum()).isEqualTo(12_500L);
    }
}
