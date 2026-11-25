package com.nhyh.joojoo.global.outbox;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Outbox relay 설정. (application.yaml 의 messaging.outbox.relay.* 바인딩)
 *
 * @param enabled     relay 가동 여부. 끄면 outbox 에 쌓이기만 한다(로컬 디버깅 등)
 * @param interval    배치 사이 대기 시간. 직전 배치가 끝난 뒤부터 잰다(fixed delay)
 * @param batchSize   한 트랜잭션에서 잡아 발행하는 최대 행 수. 행 락을 쥐는 시간을 제한한다
 * @param sendTimeout 한 메시지의 브로커 저장 확인(ack) 대기 한도. 프로듀서 delivery.timeout.ms 보다 길게 둬서
 *                    결과(성공/실패)가 확정된 뒤에 판단한다. 실패면 이번 배치를 중단하고 다음 주기에 재시도
 */
@ConfigurationProperties(prefix = "messaging.outbox.relay")
public record OutboxRelayProperties(
        boolean enabled,
        Duration interval,
        int batchSize,
        Duration sendTimeout
) {
}
