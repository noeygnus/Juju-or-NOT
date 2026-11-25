package com.nhyh.joojoo.domain.chat.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;

import com.nhyh.joojoo.domain.chat.dto.ChatAnswer;
import com.nhyh.joojoo.domain.chat.dto.ChatDoneMessage;
import com.nhyh.joojoo.domain.chat.dto.ChatErrorMessage;
import com.nhyh.joojoo.domain.chat.dto.ChatStartMessage;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.messaging.UserMessageRelay;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChatMessagePublisherTest {

    private static final long USER_ID = 7L;
    private static final UUID REQUEST_ID = UUID.fromString("b3f1c2a4-9d5e-4c11-8a7b-2f0e6d9a1c34");

    @Mock
    UserMessageRelay userMessageRelay;

    @InjectMocks
    ChatMessagePublisher publisher;

    @Test
    @DisplayName("START 를 사용자 개인 큐(/queue/chat)로 relay 를 통해 보낸다")
    void sendStart_routesToUserQueue() {
        publisher.sendStart(USER_ID, REQUEST_ID, 128L, 5011L);

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        then(userMessageRelay).should()
                .sendToUser(eq(USER_ID), eq("/queue/chat"), payloadCaptor.capture());
        assertThat(payloadCaptor.getValue()).isInstanceOfSatisfying(ChatStartMessage.class, message -> {
            assertThat(message.type()).isEqualTo("START");
            assertThat(message.requestId()).isEqualTo(REQUEST_ID);
            assertThat(message.conversationId()).isEqualTo(128L);
            assertThat(message.messageId()).isEqualTo(5011L);
        });
    }

    @Test
    @DisplayName("DONE 은 답변 메시지 id·본문·출처·생성시각을 담아 보낸다")
    void sendDone_carriesAnswerFields() {
        Instant createdAt = Instant.parse("2026-09-18T09:37:12Z");
        ChatAnswer answer = new ChatAnswer(5012L, "답변 본문", "한국거래소", createdAt);

        publisher.sendDone(USER_ID, REQUEST_ID, 128L, answer);

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        then(userMessageRelay).should()
                .sendToUser(eq(USER_ID), eq("/queue/chat"), payloadCaptor.capture());
        assertThat(payloadCaptor.getValue()).isInstanceOfSatisfying(ChatDoneMessage.class, message -> {
            assertThat(message.type()).isEqualTo("DONE");
            assertThat(message.messageId()).isEqualTo(5012L);
            assertThat(message.content()).isEqualTo("답변 본문");
            assertThat(message.source()).isEqualTo("한국거래소");
            assertThat(message.createdAt()).isEqualTo(createdAt);
        });
    }

    @Test
    @DisplayName("ERROR 는 코드 이름과 메시지를 담아 보낸다")
    void sendError_carriesCodeAndMessage() {
        publisher.sendError(USER_ID, REQUEST_ID, ErrorCode.CHATBOT_UNAVAILABLE);

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        then(userMessageRelay).should()
                .sendToUser(eq(USER_ID), eq("/queue/chat"), payloadCaptor.capture());
        assertThat(payloadCaptor.getValue()).isInstanceOfSatisfying(ChatErrorMessage.class, message -> {
            assertThat(message.type()).isEqualTo("ERROR");
            assertThat(message.code()).isEqualTo("CHATBOT_UNAVAILABLE");
            assertThat(message.message()).isEqualTo(ErrorCode.CHATBOT_UNAVAILABLE.getMessage());
        });
    }
}
