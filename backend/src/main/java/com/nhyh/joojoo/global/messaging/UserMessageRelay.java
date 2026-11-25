package com.nhyh.joojoo.global.messaging;

import com.nhyh.joojoo.global.redis.RedisMessagingProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 사용자 개인 큐 메시지를 Redis 채널로 발행해, 그 사용자의 WebSocket 세션을 가진 인스턴스가 전달하게 한다.
 *
 * <p>STOMP 브로커는 인스턴스 메모리 안의 simple broker 라서, 메시지를 만든 인스턴스와 사용자가 연결된 인스턴스가
 * 다르면 {@code convertAndSendToUser} 가 아무에게도 닿지 않는다(Blue-Green 전환 중 구 슬롯이 완성한 챗봇 답변이
 * 신 슬롯으로 재연결한 사용자에게 가지 않던 문제). 그래서 모든 인스턴스가 구독하는 채널로 발행하고, 각 인스턴스의
 * {@link UserMessageRelayListener} 가 자기 로컬 브로커로 넘긴다. 발행한 인스턴스 자신도 구독자라 로컬 전송은 따로 하지 않는다.
 *
 * <p>Redis 발행이 실패하면(장애·종료 중 연결 해제 등) 기존처럼 로컬 브로커로 직접 보낸다. 사용자가 이 인스턴스에
 * 연결돼 있으면 그대로 전달되므로, Redis 도입 전보다 나빠지지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserMessageRelay {

    private final StringRedisTemplate redis;
    private final SimpMessagingTemplate messagingTemplate;
    private final RedisMessagingProperties properties;
    private final ObjectMapper objectMapper;

    /**
     * @param destination convertAndSendToUser 와 같이 /queue 이하 경로 (앞의 /user/{userId} 는 붙이지 않는다)
     */
    public void sendToUser(Long userId, String destination, Object payload) {
        String user = String.valueOf(userId);
        try {
            String json = objectMapper.writeValueAsString(
                    new UserMessageEnvelope(user, destination, objectMapper.valueToTree(payload)));
            redis.convertAndSend(properties.userMessageChannel(), json);
        } catch (RuntimeException e) {
            // 연결 실패·종료 중 팩토리 정지·직렬화 실패 등 원인과 무관하게 로컬 전송으로 대체한다.
            log.warn("Redis 사용자 메시지 발행 실패 → 로컬 전송으로 대체: userId={}, destination={}, cause={}",
                    user, destination, e.toString());
            messagingTemplate.convertAndSendToUser(user, destination, payload);
        }
    }
}
