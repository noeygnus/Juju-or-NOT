package com.nhyh.joojoo.domain.chat.messaging;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.chat.dto.ChatAnswer;
import com.nhyh.joojoo.domain.chat.service.ChatService;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChatAnswerProcessorTest {

    private static final long USER_ID = 7L;
    private static final long CONVERSATION_ID = 128L;
    private static final UUID REQUEST_ID = UUID.fromString("b3f1c2a4-9d5e-4c11-8a7b-2f0e6d9a1c34");

    @Mock
    ChatService chatService;
    @Mock
    ChatMessagePublisher publisher;

    @InjectMocks
    ChatAnswerProcessor processor;

    @Test
    @DisplayName("답변 생성에 성공하면 DONE 을 발행한다")
    void process_success_sendsDone() {
        ChatAnswer answer = new ChatAnswer(5012L, "답변", "한국거래소", Instant.parse("2026-09-18T09:37:12Z"));
        given(chatService.generateAnswer(CONVERSATION_ID, "질문")).willReturn(answer);

        processor.process(USER_ID, REQUEST_ID, CONVERSATION_ID, "질문");

        then(publisher).should().sendDone(USER_ID, REQUEST_ID, CONVERSATION_ID, answer);
        then(publisher).should(never()).sendError(any(), any(), any());
    }

    @Test
    @DisplayName("CustomException 이 나면 해당 코드로 ERROR 를 발행한다")
    void process_customException_sendsError() {
        given(chatService.generateAnswer(CONVERSATION_ID, "질문"))
                .willThrow(new CustomException(ErrorCode.CHATBOT_UNAVAILABLE));

        processor.process(USER_ID, REQUEST_ID, CONVERSATION_ID, "질문");

        then(publisher).should().sendError(USER_ID, REQUEST_ID, ErrorCode.CHATBOT_UNAVAILABLE);
        then(publisher).should(never()).sendDone(any(), any(), any(), any());
    }

    @Test
    @DisplayName("예상치 못한 예외가 나면 CHATBOT_UNAVAILABLE ERROR 를 발행한다")
    void process_unexpectedException_sendsChatbotUnavailable() {
        given(chatService.generateAnswer(CONVERSATION_ID, "질문"))
                .willThrow(new RuntimeException("boom"));

        processor.process(USER_ID, REQUEST_ID, CONVERSATION_ID, "질문");

        then(publisher).should().sendError(USER_ID, REQUEST_ID, ErrorCode.CHATBOT_UNAVAILABLE);
    }
}
