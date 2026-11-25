package com.nhyh.joojoo.domain.chat.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.chat.dto.ChatAcceptResult;
import com.nhyh.joojoo.domain.chat.dto.ChatAnswer;
import com.nhyh.joojoo.domain.chat.dto.ChatSendCommand;
import com.nhyh.joojoo.domain.chat.service.ChatService;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.security.Principal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class ChatMessageControllerTest {

    private static final long USER_ID = 7L;
    private static final UUID REQUEST_ID = UUID.fromString("b3f1c2a4-9d5e-4c11-8a7b-2f0e6d9a1c34");

    @Mock
    ChatService chatService;
    @Mock
    ChatAnswerProcessor answerProcessor;
    @Mock
    ChatMessagePublisher publisher;

    @InjectMocks
    ChatMessageController controller;

    Principal principal;

    @BeforeEach
    void setUp() {
        principal = mock(Principal.class);
        // principal 이 null 인 테스트에서는 호출되지 않으므로 lenient 처리한다.
        lenient().when(principal.getName()).thenReturn(String.valueOf(USER_ID));
    }

    @Test
    @DisplayName("신규 요청이면 START 를 보내고 답변 생성을 비동기로 위임한다(DONE 은 보내지 않음)")
    void handle_newRequest_sendsStartAndDelegates() {
        ChatSendCommand command = new ChatSendCommand(128L, REQUEST_ID, "질문");
        given(chatService.accept(eq(USER_ID), any())).willReturn(ChatAcceptResult.accepted(128L, 5011L, false));

        controller.handle(command, principal);

        then(publisher).should().sendStart(USER_ID, REQUEST_ID, 128L, 5011L);
        then(answerProcessor).should().process(USER_ID, REQUEST_ID, 128L, "질문");
        then(publisher).should(never()).sendDone(any(), any(), any(), any());
    }

    @Test
    @DisplayName("멱등 재요청(답변 완료)이면 START 후 기존 답변으로 DONE 을 보내고 비동기 생성을 하지 않는다")
    void handle_duplicateDone_sendsStartAndExistingDone() {
        ChatSendCommand command = new ChatSendCommand(128L, REQUEST_ID, "질문");
        ChatAnswer answer = new ChatAnswer(5012L, "답변", "한국거래소", Instant.parse("2026-09-18T09:37:12Z"));
        given(chatService.accept(eq(USER_ID), any()))
                .willReturn(ChatAcceptResult.duplicateDone(128L, 5011L, answer));

        controller.handle(command, principal);

        then(publisher).should().sendStart(USER_ID, REQUEST_ID, 128L, 5011L);
        then(publisher).should().sendDone(USER_ID, REQUEST_ID, 128L, answer);
        then(answerProcessor).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("멱등 재요청(처리 중)이면 START 만 보내고 DONE·비동기 생성을 하지 않는다")
    void handle_duplicateInProgress_sendsStartOnly() {
        ChatSendCommand command = new ChatSendCommand(128L, REQUEST_ID, "질문");
        given(chatService.accept(eq(USER_ID), any()))
                .willReturn(ChatAcceptResult.duplicateInProgress(128L, 5011L));

        controller.handle(command, principal);

        then(publisher).should().sendStart(USER_ID, REQUEST_ID, 128L, 5011L);
        then(publisher).should(never()).sendDone(any(), any(), any(), any());
        then(answerProcessor).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("requestId 가 없으면 INVALID_MESSAGE ERROR 를 보내고 접수하지 않는다")
    void handle_missingRequestId_sendsInvalidMessageError() {
        ChatSendCommand command = new ChatSendCommand(128L, null, "질문");

        controller.handle(command, principal);

        then(publisher).should().sendError(USER_ID, null, ErrorCode.INVALID_MESSAGE);
        then(chatService).should(never()).accept(any(), any());
        then(publisher).should(never()).sendStart(any(), any(), any(), any());
    }

    @Test
    @DisplayName("접수 중 CustomException 이 나면 START 없이 해당 코드의 ERROR 를 보낸다")
    void handle_acceptThrows_sendsError() {
        ChatSendCommand command = new ChatSendCommand(128L, REQUEST_ID, "질문");
        given(chatService.accept(eq(USER_ID), any()))
                .willThrow(new CustomException(ErrorCode.CONVERSATION_ACCESS_DENIED));

        controller.handle(command, principal);

        then(publisher).should().sendError(USER_ID, REQUEST_ID, ErrorCode.CONVERSATION_ACCESS_DENIED);
        then(publisher).should(never()).sendStart(any(), any(), any(), any());
        then(answerProcessor).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("동시 중복으로 UNIQUE 위반이 나면 기존 결과로 대체해 멱등 처리한다")
    void handle_concurrentDuplicate_resolvesExisting() {
        ChatSendCommand command = new ChatSendCommand(128L, REQUEST_ID, "질문");
        ChatAnswer answer = new ChatAnswer(5012L, "답변", null, Instant.parse("2026-09-18T09:37:12Z"));
        given(chatService.accept(eq(USER_ID), any()))
                .willThrow(new DataIntegrityViolationException("duplicate request_id"));
        given(chatService.resolveExisting(REQUEST_ID))
                .willReturn(Optional.of(ChatAcceptResult.duplicateDone(128L, 5011L, answer)));

        controller.handle(command, principal);

        then(publisher).should().sendStart(USER_ID, REQUEST_ID, 128L, 5011L);
        then(publisher).should().sendDone(USER_ID, REQUEST_ID, 128L, answer);
        then(answerProcessor).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("전용 스레드풀 큐가 가득 차 거부되면 START 후 CHATBOT_BUSY ERROR 를 보낸다")
    void handle_taskRejected_sendsChatbotBusy() {
        ChatSendCommand command = new ChatSendCommand(128L, REQUEST_ID, "질문");
        given(chatService.accept(eq(USER_ID), any())).willReturn(ChatAcceptResult.accepted(128L, 5011L, false));
        org.mockito.BDDMockito.willThrow(new TaskRejectedException("queue full"))
                .given(answerProcessor).process(USER_ID, REQUEST_ID, 128L, "질문");

        controller.handle(command, principal);

        then(publisher).should().sendStart(USER_ID, REQUEST_ID, 128L, 5011L);
        then(publisher).should().sendError(USER_ID, REQUEST_ID, ErrorCode.CHATBOT_BUSY);
        then(publisher).should(never()).sendDone(any(), any(), any(), any());
    }

    @Test
    @DisplayName("principal 이 없으면 UNAUTHORIZED 를 던진다(CONNECT 오류 핸들러 위임)")
    void handle_noPrincipal_throwsUnauthorized() {
        ChatSendCommand command = new ChatSendCommand(128L, REQUEST_ID, "질문");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> controller.handle(command, null))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.UNAUTHORIZED);

        assertThat(command.requestId()).isEqualTo(REQUEST_ID);
        then(publisher).shouldHaveNoInteractions();
    }
}
