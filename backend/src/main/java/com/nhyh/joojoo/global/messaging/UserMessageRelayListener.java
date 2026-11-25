package com.nhyh.joojoo.global.messaging;

import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Redis 사용자 메시지 채널을 구독해 받은 메시지를 이 인스턴스의 로컬 STOMP 브로커로 넘긴다.
 *
 * <p>모든 인스턴스가 같은 메시지를 받는다. 그 사용자의 세션이 없는 인스턴스에서는 simple broker 가 구독자를 찾지 못해
 * 조용히 버리므로, 결과적으로 세션을 가진 인스턴스에서만 전달된다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserMessageRelayListener implements MessageListener {

    /** 사용자 개인 큐만 중계한다. 공유 topic 이나 다른 경로가 섞여 들어와도 보내지 않는다. */
    private static final String USER_QUEUE_PREFIX = "/queue/";

    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        UserMessageEnvelope envelope;
        try {
            envelope = objectMapper.readValue(body, UserMessageEnvelope.class);
        } catch (JacksonException e) {
            log.warn("Redis 사용자 메시지 파싱 실패(무시): body={}", body, e);
            return;
        }
        if (envelope.userId() == null || envelope.payload() == null
                || envelope.destination() == null || !envelope.destination().startsWith(USER_QUEUE_PREFIX)) {
            log.warn("Redis 사용자 메시지 형식 오류(무시): userId={}, destination={}",
                    envelope.userId(), envelope.destination());
            return;
        }
        messagingTemplate.convertAndSendToUser(envelope.userId(), envelope.destination(), envelope.payload());
    }
}
