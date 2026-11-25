package com.nhyh.joojoo.global.outbox;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 발행 완료 Outbox 행 정리 설정. (application.yaml 의 messaging.outbox.cleanup.* 바인딩)
 *
 * @param retention 발행 완료 후 보관 기간. 브로커 메시지 보관(7일)과 맞춰, 그 사이엔 DB 에서도 발행 이력을 추적할 수 있다
 * @param batchSize 한 트랜잭션에서 지우는 최대 행 수
 */
@ConfigurationProperties(prefix = "messaging.outbox.cleanup")
public record OutboxCleanupProperties(
        Duration retention,
        int batchSize
) {
}
