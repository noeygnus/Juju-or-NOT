package com.nhyh.joojoo.global.config;

import com.nhyh.joojoo.global.kafka.KafkaTopicProperties;
import lombok.RequiredArgsConstructor;
import java.time.Duration;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * 앱이 사용하는 Kafka 토픽을 선언한다.
 *
 * <p>브로커는 토픽 자동 생성을 꺼 두었으므로(오타 토픽 방지) 토픽은 여기서만 만든다. 기동 시
 * {@code KafkaAdmin} 이 NewTopic 빈을 모아 없는 토픽만 생성하고, 이미 있으면 그대로 둔다.
 */
@Configuration
@RequiredArgsConstructor
public class KafkaTopicConfig {

    /** 브로커가 1대라 복제본을 둘 곳이 없다. 브로커를 늘리면 함께 올릴 것. */
    private static final int REPLICAS = 1;
    private static final Duration DLT_RETENTION = Duration.ofDays(30);

    private final KafkaTopicProperties topics;

    @Bean
    public NewTopic orderAcceptedTopic() {
        return TopicBuilder.name(topics.orderAccepted())
                .partitions(topics.orderAcceptedPartitions())
                .replicas(REPLICAS)
                .build();
    }

    @Bean
    public NewTopic orderFilledTopic() {
        return TopicBuilder.name(topics.orderFilled())
                .partitions(topics.orderFilledPartitions())
                .replicas(REPLICAS)
                .build();
    }

    /**
     * 반송함은 원본과 파티션 수를 맞춘다. 반송 시 원본 파티션 번호를 그대로 쓰므로(같은 키 = 같은 파티션),
     * 파티션이 모자라면 반송 자체가 실패한다.
     */
    @Bean
    public NewTopic orderAcceptedDltTopic() {
        return dlt(topics.orderAccepted(), topics.orderAcceptedPartitions());
    }

    @Bean
    public NewTopic orderFilledDltTopic() {
        return dlt(topics.orderFilled(), topics.orderFilledPartitions());
    }

    /** 반송함은 원인 분석·재처리 여유를 위해 원본(브로커 기본 7일)보다 길게 30일 보관한다. */
    private NewTopic dlt(String sourceTopic, int partitions) {
        return TopicBuilder.name(KafkaTopicProperties.dltOf(sourceTopic))
                .partitions(partitions)
                .replicas(REPLICAS)
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(DLT_RETENTION.toMillis()))
                .build();
    }
}
