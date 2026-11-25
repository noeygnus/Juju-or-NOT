package com.nhyh.joojoo.global.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.connection.Message;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class UserMessageRelayListenerTest {

    private static final String CHANNEL = "stg.ws:user-messages";

    @Mock
    SimpMessagingTemplate messagingTemplate;

    ObjectMapper objectMapper = JsonMapper.builder().build();

    UserMessageRelayListener listener;

    @BeforeEach
    void setUp() {
        listener = new UserMessageRelayListener(messagingTemplate, objectMapper);
    }

    private static Message message(String body) {
        return new DefaultMessage(CHANNEL.getBytes(StandardCharsets.UTF_8), body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("수신한 봉투의 userId·destination·payload 로 로컬 사용자 큐에 전달한다")
    void onMessage_forwardsToLocalUserQueue() {
        String payload = "{\"type\":\"DONE\",\"content\":\"답변 본문\"}";

        listener.onMessage(message(
                "{\"userId\":\"7\",\"destination\":\"/queue/chat\",\"payload\":" + payload + "}"), null);

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        then(messagingTemplate).should().convertAndSendToUser(eq("7"), eq("/queue/chat"), payloadCaptor.capture());
        assertThat(payloadCaptor.getValue()).isEqualTo(objectMapper.readTree(payload));
    }

    @Test
    @DisplayName("JSON 이 아닌 메시지는 예외 없이 무시한다")
    void onMessage_ignoresMalformedJson() {
        listener.onMessage(message("not-json"), null);

        then(messagingTemplate).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("사용자 개인 큐(/queue/)가 아닌 destination 은 전달하지 않는다")
    void onMessage_ignoresNonUserQueueDestination() {
        listener.onMessage(message(
                "{\"userId\":\"7\",\"destination\":\"/topic/stocks/prices\",\"payload\":{\"type\":\"X\"}}"), null);

        then(messagingTemplate).shouldHaveNoInteractions();
    }
}
