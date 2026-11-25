package com.nhyh.joojoo.global.config;

import com.nhyh.joojoo.global.messaging.UserMessageRelayListener;
import com.nhyh.joojoo.global.redis.RedisMessagingProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Redis Pub/Sub 구독 설정. 사용자 메시지 채널을 {@link UserMessageRelayListener}에 연결한다.
 *
 * <p>컨테이너는 SmartLifecycle 이라 기동 시 구독하고 종료 시 해제한다. Redis 가 내려가 있어도 기동은 막지 않고
 * (구독 등록 대기 후 넘어감) 백오프로 재구독을 시도한다.
 */
@Configuration
public class RedisPubSubConfig {

    @Bean
    public RedisMessageListenerContainer redisMessageListenerContainer(
            RedisConnectionFactory connectionFactory,
            UserMessageRelayListener userMessageRelayListener,
            RedisMessagingProperties properties) {

        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(userMessageRelayListener, new ChannelTopic(properties.userMessageChannel()));
        return container;
    }
}
