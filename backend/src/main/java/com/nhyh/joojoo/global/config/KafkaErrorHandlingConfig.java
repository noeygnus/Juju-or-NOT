package com.nhyh.joojoo.global.config;

import com.nhyh.joojoo.global.kafka.KafkaRetryProperties;
import com.nhyh.joojoo.global.kafka.KafkaTopicProperties;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.util.backoff.BackOff;

/**
 * 모든 {@code @KafkaListener} 에 공통 적용되는 처리 실패 정책. (Boot 가 CommonErrorHandler 빈을 컨테이너에 자동 적용)
 *
 * <p><b>재시도할 실패</b>(기본): 데드락·락 대기 초과·DB 연결 순간 끊김처럼 잠시 뒤 풀리는 실패. 간격을 늘려 가며 재시도한다.
 * 재시도 중에는 같은 파티션의 다음 메시지가 기다리므로(순서 유지) 총 대기 시간을 짧게(약 12.5초) 제한한다.
 *
 * <p><b>재시도하지 않을 실패</b>: 같은 메시지를 다시 처리해도 결과가 같은 실패(형식이 틀린 주문 ID 등). 바로 반송한다.
 * 역직렬화·타입 변환 실패는 spring-kafka 가 이미 재시도 불가로 분류하고, 여기서 {@link IllegalArgumentException}을 더한다.
 *
 * <p><b>반송(DLT)</b>: 재시도를 다 쓰거나 재시도 불가면 메시지를 버리지 않고 {@code <원본 토픽>.DLT} 의 같은 파티션으로 옮긴다.
 * 반송 메시지 헤더에 원본 토픽·오프셋·예외 정보가 남는다. 반송 후 오프셋은 커밋되어 다음 메시지로 넘어간다
 * (반송된 시장가 주문은 ACCEPTED 로 남으며 정체 주문 정리 대상이 된다).
 */
@Slf4j
@Configuration
public class KafkaErrorHandlingConfig {

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate,
                                                 KafkaRetryProperties retry) {
        DeadLetterPublishingRecoverer toDlt =
                new DeadLetterPublishingRecoverer(kafkaTemplate, KafkaErrorHandlingConfig::dltDestination);
        ConsumerRecordRecoverer recoverer = (record, exception) -> {
            log.error("Kafka message sent to DLT: topic={}, partition={}, offset={}, key={}, value={}",
                    record.topic(), record.partition(), record.offset(), record.key(), record.value(), exception);
            toDlt.accept(record, exception);
        };
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff(retry));
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }

    /** 원본과 같은 파티션 번호의 반송함으로 보낸다(같은 키의 실패 메시지가 한 줄에 순서대로 모인다). */
    static TopicPartition dltDestination(ConsumerRecord<?, ?> record, Exception exception) {
        return new TopicPartition(KafkaTopicProperties.dltOf(record.topic()), record.partition());
    }

    static BackOff backOff(KafkaRetryProperties retry) {
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(retry.maxRetries());
        backOff.setInitialInterval(retry.initialInterval().toMillis());
        backOff.setMultiplier(retry.multiplier());
        backOff.setMaxInterval(retry.maxInterval().toMillis());
        return backOff;
    }
}
