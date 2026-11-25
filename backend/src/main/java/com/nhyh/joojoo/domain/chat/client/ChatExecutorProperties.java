package com.nhyh.joojoo.domain.chat.client;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 챗봇 AI 처리 전용 스레드풀(chatTaskExecutor) 설정.
 *
 * <p>AI 호출은 최대 수십 초 blocking I/O 라, 이 작업을 주문·포트폴리오 실시간 push 와 같은
 * 기본 executor 에 두면 AI 지연이 거래 흐름을 잠식할 수 있다. 전용 풀로 격리(Bulkhead)하고
 * 유한 큐 + 거부 정책으로 폭주 시 무한 대기·메모리 폭증 대신 빠르게 실패(fail-fast)하도록 한다.
 *
 * <ul>
 *   <li>{@code corePoolSize}: 상시 유지 스레드 수. 인터랙티브·I/O-bound 특성상 max 와 같게 두어
 *       큐에 쌓기 전에 곧바로 동시 처리하도록 한다.</li>
 *   <li>{@code maxPoolSize}: 동시 AI 호출 상한. AI 서버의 동시 처리 용량에 맞춰 튜닝한다.</li>
 *   <li>{@code queueCapacity}: 버스트 흡수용 큐 용량. 초과분은 거부되어 CHATBOT_BUSY 로 응답한다.</li>
 *   <li>{@code keepAlive}: 코어 초과 스레드의 유휴 회수 기준 시간.</li>
 *   <li>{@code awaitTermination}: lifecycle stop 대기(timeout-per-shutdown-phase)를 넘긴 작업을 destroy 단계에서
 *       중단(interrupt)한 뒤 종료를 기다리는 최대 시간.</li>
 *   <li>{@code threadNamePrefix}: 스레드 덤프·로그 식별용 접두사.</li>
 * </ul>
 */
@ConfigurationProperties(prefix = "ai.chat.executor")
public record ChatExecutorProperties(
    Integer corePoolSize,
    Integer maxPoolSize,
    Integer queueCapacity,
    Duration keepAlive,
    Duration awaitTermination,
    String threadNamePrefix
) {
}
