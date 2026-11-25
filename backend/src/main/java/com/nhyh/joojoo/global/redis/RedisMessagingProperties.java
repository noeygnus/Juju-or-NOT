package com.nhyh.joojoo.global.redis;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Redis Pub/Sub 채널 설정. (application.yaml 의 messaging.redis.* 바인딩)
 *
 * <p>운영·staging 이 한 Redis 를 공유하므로 채널 이름 앞에 환경 prefix 를 붙여 분리한다({@code KafkaTopicProperties}와
 * 같은 방식). 다만 Kafka 와 달리 운영도 {@code prod.} 를 명시한다(Jenkinsfile 이 주입). 채널을 섞으면 다른 환경의
 * 챗봇 답변이 같은 userId 의 사용자 화면에 뜨므로, 어느 환경이든 주입이 빠졌을 때 상대 환경 채널이 아니라
 * 아무도 쓰지 않는 무 prefix 채널로 가게 하기 위해서다.
 *
 * @param envPrefix 채널 이름 앞에 붙는 환경 구분자 (예: {@code prod.}, {@code stg.}). 미설정이면 빈 값
 */
@ConfigurationProperties(prefix = "messaging.redis")
public record RedisMessagingProperties(String envPrefix) {

    private static final String USER_MESSAGES = "ws:user-messages";

    public RedisMessagingProperties {
        envPrefix = envPrefix == null ? "" : envPrefix;
    }

    /** 사용자 개인 큐(/user/queue/**) 메시지를 인스턴스 간에 전달하는 채널. 모든 인스턴스가 구독한다. */
    public String userMessageChannel() {
        return envPrefix + USER_MESSAGES;
    }
}
