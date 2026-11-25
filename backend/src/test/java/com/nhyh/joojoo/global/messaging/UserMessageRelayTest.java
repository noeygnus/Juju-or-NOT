package com.nhyh.joojoo.global.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.nhyh.joojoo.global.redis.RedisMessagingProperties;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class UserMessageRelayTest {

    private static final long USER_ID = 7L;
    private static final String DESTINATION = "/queue/chat";

    @Mock
    StringRedisTemplate redis;

    @Mock
    SimpMessagingTemplate messagingTemplate;

    ObjectMapper objectMapper = JsonMapper.builder().build();

    UserMessageRelay relay;

    record SamplePayload(String type, Instant createdAt) {
    }

    @BeforeEach
    void setUp() {
        relay = new UserMessageRelay(redis, messagingTemplate, new RedisMessagingProperties("stg."), objectMapper);
    }

    @Test
    @DisplayName("Redis 발행에 성공하면 환경 prefix 채널로 봉투를 보내고 로컬 브로커로는 직접 보내지 않는다")
    void sendToUser_publishesEnvelopeToPrefixedChannel() {
        SamplePayload payload = new SamplePayload("DONE", Instant.parse("2026-09-18T09:37:12Z"));

        relay.sendToUser(USER_ID, DESTINATION, payload);

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        then(redis).should().convertAndSend(eq("stg.ws:user-messages"), jsonCaptor.capture());
        UserMessageEnvelope envelope = objectMapper.readValue(jsonCaptor.getValue(), UserMessageEnvelope.class);
        assertThat(envelope.userId()).isEqualTo("7");
        assertThat(envelope.destination()).isEqualTo(DESTINATION);
        JsonNode expected = objectMapper.readTree("{\"type\":\"DONE\",\"createdAt\":\"2026-09-18T09:37:12Z\"}");
        assertThat(envelope.payload()).isEqualTo(expected);
        then(messagingTemplate).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("Redis 발행에 실패하면 같은 payload 를 로컬 브로커 사용자 큐로 대체 전송한다")
    void sendToUser_fallsBackToLocal_whenRedisFails() {
        SamplePayload payload = new SamplePayload("DONE", Instant.parse("2026-09-18T09:37:12Z"));
        willThrow(new RedisConnectionFailureException("down")).given(redis).convertAndSend(anyString(), anyString());

        relay.sendToUser(USER_ID, DESTINATION, payload);

        then(messagingTemplate).should().convertAndSendToUser("7", DESTINATION, payload);
    }
}
