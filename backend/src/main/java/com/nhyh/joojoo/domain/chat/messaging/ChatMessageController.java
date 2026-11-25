package com.nhyh.joojoo.domain.chat.messaging;

import com.nhyh.joojoo.domain.chat.dto.ChatAcceptResult;
import com.nhyh.joojoo.domain.chat.dto.ChatSendCommand;
import com.nhyh.joojoo.domain.chat.service.ChatService;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.security.Principal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

/**
 * 대화하기 STOMP 핸들러. SEND /app/chat 로 질문을 받아 접수(START) 후 비동기로 답변(DONE)을 전달한다.
 * 처리 중 오류는 연결을 끊지 않고 동일 구독 채널(/user/queue/chat)로 ERROR 프레임으로 전달한다.
 * 인증은 CONNECT 단계의 StompAuthChannelInterceptor 가 처리하며, principal 이름이 userId 다.
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class ChatMessageController {

    private final ChatService chatService;
    private final ChatAnswerProcessor answerProcessor;
    private final ChatMessagePublisher publisher;

    @MessageMapping("/chat")
    public void handle(@Payload ChatSendCommand command, Principal principal) {
        if (principal == null) {
            // 라우팅 키가 없어 개인 큐로 보낼 수 없으므로 CONNECT 오류 핸들러에 위임한다.
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }
        Long userId = Long.valueOf(principal.getName());
        UUID requestId = command.requestId();

        try {
            if (requestId == null) {
                throw new CustomException(ErrorCode.INVALID_MESSAGE);
            }
            ChatAcceptResult result = acceptWithIdempotency(userId, command, requestId);
            publisher.sendStart(userId, requestId, result.conversationId(), result.userMessageId());

            if (result.existingAnswer() != null) {
                // 멱등 재요청(답변 완료): 재생성 없이 기존 답변을 그대로 전달
                publisher.sendDone(userId, requestId, result.conversationId(), result.existingAnswer());
                return;
            }
            if (result.inProgress()) {
                // 멱등 재요청(처리 중): 원 요청이 DONE 을 전달하므로 여기서는 아무것도 하지 않는다
                return;
            }
            answerProcessor.process(userId, requestId, result.conversationId(), command.query());
        } catch (CustomException e) {
            publisher.sendError(userId, requestId, e.getErrorCode());
        } catch (TaskRejectedException e) {
            // 전용 스레드풀 큐가 가득 찬 경우: 무한 대기 대신 즉시 재시도 안내로 응답한다.
            // 부하 테스트가 어려운 환경이라, 실제 거부 발생 여부를 관측해 풀/큐 튜닝의 근거로 삼는다.
            log.warn("챗봇 요청 거부(스레드풀 포화): userId={}, requestId={}", userId, requestId);
            publisher.sendError(userId, requestId, ErrorCode.CHATBOT_BUSY);
        } catch (Exception e) {
            log.error("챗봇 요청 처리 실패: userId={}", userId, e);
            publisher.sendError(userId, requestId, ErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    /** 동시 중복 삽입(request_id UNIQUE 위반) 시 기존 결과로 대체해 멱등성을 보장한다. */
    private ChatAcceptResult acceptWithIdempotency(Long userId, ChatSendCommand command, UUID requestId) {
        try {
            return chatService.accept(userId, command);
        } catch (DataIntegrityViolationException e) {
            return chatService.resolveExisting(requestId)
                    .orElseThrow(() -> new CustomException(ErrorCode.CHATBOT_UNAVAILABLE));
        }
    }
}
