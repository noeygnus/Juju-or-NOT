package com.nhyh.joojoo.global.kafka;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 컨슈머 처리 실패 시 재시도 간격 설정. (application.yaml 의 messaging.kafka.retry.* 바인딩)
 *
 * <p>대기 시간은 initialInterval 부터 multiplier 배씩 늘고 maxInterval 에서 멈춘다. maxRetries 번 재시도해도 실패하면
 * 반송함(DLT)으로 옮긴다. 기본값(0.5s·2배·5s·5회)이면 0.5 → 1 → 2 → 4 → 5초, 합계 약 12.5초 동안 재시도한다.
 *
 * @param maxRetries 첫 시도 이후 재시도 횟수
 */
@ConfigurationProperties(prefix = "messaging.kafka.retry")
public record KafkaRetryProperties(
        Duration initialInterval,
        double multiplier,
        Duration maxInterval,
        int maxRetries
) {
}
