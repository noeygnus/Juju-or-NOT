package com.nhyh.joojoo.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.nhyh.joojoo.domain.chat.client.ChatExecutorProperties;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * ChatAsyncConfig 배선(wiring) 단위 테스트.
 * 프로퍼티 값이 chatTaskExecutor 의 풀 파라미터·거부 정책에 그대로 반영되는지 검증한다.
 * (설정이 조용히 깨지는 것을 막는 안전망)
 */
class ChatAsyncConfigTest {

    private ThreadPoolTaskExecutor executor(ChatExecutorProperties properties) {
        return new ChatAsyncConfig(properties).chatTaskExecutor();
    }

    @Test
    @DisplayName("프로퍼티대로 core/max/queue/keepAlive/threadNamePrefix 를 배선한다")
    void bindsPoolParameters() {
        ChatExecutorProperties properties = new ChatExecutorProperties(
                4, 9, 20, Duration.ofSeconds(60), Duration.ofSeconds(65), "chat-ai-");

        ThreadPoolTaskExecutor executor = executor(properties);

        assertThat(executor.getCorePoolSize()).isEqualTo(4);
        assertThat(executor.getMaxPoolSize()).isEqualTo(9);
        assertThat(executor.getQueueCapacity()).isEqualTo(20);
        assertThat(executor.getKeepAliveSeconds()).isEqualTo(60);
        assertThat(executor.getThreadNamePrefix()).isEqualTo("chat-ai-");
    }

    @Test
    @DisplayName("큐 초과 시 즉시 거부하도록 AbortPolicy 를 사용한다")
    void usesAbortPolicy() {
        ChatExecutorProperties properties = new ChatExecutorProperties(
                8, 8, 20, Duration.ofSeconds(60), Duration.ofSeconds(65), "chat-ai-");

        ThreadPoolTaskExecutor executor = executor(properties);

        assertThat(executor.getThreadPoolExecutor().getRejectedExecutionHandler())
                .isInstanceOf(ThreadPoolExecutor.AbortPolicy.class);
    }

    @Test
    @DisplayName("컨텍스트 종료 시 진행 중 작업이 phase 0 빈(Redis 연결 팩토리 위치) 정지 전에 끝난다")
    void completesRunningTaskBeforePhaseZeroStops() throws InterruptedException {
        ChatExecutorProperties properties = new ChatExecutorProperties(
                1, 1, 1, Duration.ofSeconds(60), Duration.ofSeconds(5), "chat-ai-");
        PhaseZeroLifecycle redisLike = new PhaseZeroLifecycle();

        GenericApplicationContext context = new GenericApplicationContext();
        context.registerBean("chatTaskExecutor", ThreadPoolTaskExecutor.class,
                () -> new ChatAsyncConfig(properties).chatTaskExecutor());
        context.registerBean("redisLike", PhaseZeroLifecycle.class, () -> redisLike);
        context.refresh();

        CountDownLatch started = new CountDownLatch(1);
        AtomicBoolean phaseZeroRunningAtTaskEnd = new AtomicBoolean(false);
        context.getBean(ThreadPoolTaskExecutor.class).execute(() -> {
            started.countDown();
            try {
                Thread.sleep(300); // AI 호출 대신
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            phaseZeroRunningAtTaskEnd.set(redisLike.isRunning()); // DONE 발행 시점
        });
        started.await();

        context.close();

        assertThat(phaseZeroRunningAtTaskEnd).isTrue();
    }

    /** LettuceConnectionFactory 와 같은 phase 0 SmartLifecycle. */
    static class PhaseZeroLifecycle implements SmartLifecycle {

        private volatile boolean running;

        @Override
        public void start() {
            running = true;
        }

        @Override
        public void stop() {
            running = false;
        }

        @Override
        public boolean isRunning() {
            return running;
        }

        @Override
        public int getPhase() {
            return 0;
        }
    }
}
