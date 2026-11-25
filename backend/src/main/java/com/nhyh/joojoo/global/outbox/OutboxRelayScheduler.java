package com.nhyh.joojoo.global.outbox;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

/**
 * Outbox relay 를 <b>전용 스레드</b>에서 주기 실행한다.
 *
 * <p><b>왜 @Scheduled 가 아닌가</b>: 모든 @Scheduled 는 스레드 1개(pool.size 기본값)를 공유한다. relay 는 브로커
 * ack 를 기다리므로 브로커가 느리거나 죽으면 대기 시간만큼 시세 엔진 틱·지정가 매칭까지 멈춘다. 전용 스레드로
 * 격리해(Bulkhead, ChatAsyncConfig 와 같은 원칙) relay 지연이 다른 스케줄 작업에 번지지 않게 한다.
 *
 * <p><b>왜 TaskScheduler 빈이 아닌가</b>: TaskScheduler 빈을 등록하면 Boot 가 기본 스케줄러를 만들지 않아 모든
 * @Scheduled 가 이 relay 스레드로 옮겨 온다. 그래서 스케줄러를 빈으로 노출하지 않고 여기서 직접 만들고,
 * 앱 생명주기(SmartLifecycle)에 맞춰 시작·종료한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "messaging.outbox.relay", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelayScheduler implements SmartLifecycle {

    /**
     * 종료 시 진행 중 배치를 마무리할 최대 대기. 정상 배치는 ms 단위라 충분하다. 브로커 장애로 넘기면 스레드가
     * 인터럽트되어 배치가 중단되고, ack 를 못 받은 행은 미발행으로 남아 새 컨테이너의 relay 가 이어서 보낸다(유실 없음).
     * docker stop -t 30 안에 graceful shutdown(20s)과 함께 끝나도록 짧게 둔다.
     */
    private static final int AWAIT_TERMINATION_SECONDS = 10;

    private final OutboxRelay outboxRelay;
    private final OutboxRelayProperties properties;

    private ThreadPoolTaskScheduler scheduler;

    @Override
    public void start() {
        ThreadPoolTaskScheduler s = new ThreadPoolTaskScheduler();
        s.setPoolSize(1);
        s.setThreadNamePrefix("outbox-relay-");
        s.setWaitForTasksToCompleteOnShutdown(true);
        s.setAwaitTerminationSeconds(AWAIT_TERMINATION_SECONDS);
        s.initialize();
        s.scheduleWithFixedDelay(this::drain, properties.interval());
        this.scheduler = s;
        log.info("Outbox relay started: interval={}, batchSize={}", properties.interval(), properties.batchSize());
    }

    /**
     * 가득 찬 배치(= 뒤에 더 있을 수 있음)가 나오면 대기 없이 이어서 보내 적체를 빨리 푼다.
     * 예외를 밖으로 던지면 scheduleWithFixedDelay 가 이후 실행을 모두 멈추므로 반드시 여기서 잡는다.
     */
    private void drain() {
        try {
            while (!Thread.currentThread().isInterrupted()
                    && outboxRelay.relayBatch() == properties.batchSize()) {
                // 다음 배치로 계속
            }
        } catch (Exception e) {
            log.error("Outbox relay batch failed, will retry next interval", e);
        }
    }

    @Override
    public void stop() {
        if (scheduler != null) {
            scheduler.shutdown();   // 진행 중 배치는 AWAIT_TERMINATION_SECONDS 안에서 마무리
            scheduler = null;
            log.info("Outbox relay stopped");
        }
    }

    @Override
    public boolean isRunning() {
        return scheduler != null;
    }
}
