package com.nhyh.joojoo.global.config;

import com.nhyh.joojoo.domain.chat.client.ChatExecutorProperties;
import java.util.concurrent.ThreadPoolExecutor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 챗봇 AI 처리 전용 스레드풀(chatTaskExecutor)을 정의한다.
 *
 * <p>느린 AI 호출(최대 수십 초)을 주문·포트폴리오 실시간 push 와 분리(Bulkhead)해, AI 지연이
 * 거래 흐름의 스레드를 잠식하지 못하게 한다. {@code AsyncConfigurer}는 구현하지 않는다 —
 * 기본 executor 를 덮어쓰면 qualifier 없는 다른 {@code @Async}(포트폴리오 실시간 push)까지 영향받으므로,
 * 이름 있는 빈만 추가해 챗봇 처리만 이 풀로 옮긴다.
 *
 * <p>유한 큐 + {@link ThreadPoolExecutor.AbortPolicy}를 사용해 폭주 시 무한 대기·메모리 폭증 대신
 * 즉시 거부한다. 거부 시 {@code ThreadPoolTaskExecutor}가 던지는 {@code TaskRejectedException}을
 * 호출부(STOMP 핸들러)가 잡아 CHATBOT_BUSY 로 응답한다.
 */
@Configuration
@RequiredArgsConstructor
public class ChatAsyncConfig {

    private final ChatExecutorProperties properties;

    @Bean("chatTaskExecutor")
    public ThreadPoolTaskExecutor chatTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(properties.corePoolSize());
        executor.setMaxPoolSize(properties.maxPoolSize());
        executor.setQueueCapacity(properties.queueCapacity());
        executor.setKeepAliveSeconds((int) properties.keepAlive().toSeconds());
        executor.setThreadNamePrefix(properties.threadNamePrefix());
        // 큐가 가득 차면 RejectedExecutionException 을 던져 호출부가 CHATBOT_BUSY 로 응답하도록 한다(fail-fast).
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        // 배포·재시작 시 진행 중인 답변 생성은 lifecycle stop 단계(phase MAX/2)에서 마무리를 기다린다
        // (상한 spring.lifecycle.timeout-per-shutdown-phase). 이 단계가 LettuceConnectionFactory(phase 0) 정지보다
        // 먼저라 DONE 을 Redis 로 발행할 수 있다. setWaitForTasksToCompleteOnShutdown(true) 를 켜면 lateShutdown 으로
        // 이 대기를 건너뛰고 destroy 단계에서야 기다려, Redis 연결이 닫힌 뒤 발행이 실패하므로 켜지 않는다.
        executor.setAwaitTerminationSeconds((int) properties.awaitTermination().toSeconds());
        executor.initialize();
        return executor;
    }
}
