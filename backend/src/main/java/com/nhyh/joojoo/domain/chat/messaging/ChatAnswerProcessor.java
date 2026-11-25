package com.nhyh.joojoo.domain.chat.messaging;

import com.nhyh.joojoo.domain.chat.dto.ChatAnswer;
import com.nhyh.joojoo.domain.chat.service.ChatService;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * AI 답변 생성을 별도 스레드에서 수행하고 결과를 DONE/ERROR 로 발행한다.
 *
 * <p>{@code @MessageMapping} 핸들러는 START 만 즉시 보내고 이 메서드를 비동기로 호출한 뒤 곧바로 반환하므로,
 * 수십 초 걸리는 AI 호출이 STOMP 인바운드 스레드를 점유하지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatAnswerProcessor {

    private final ChatService chatService;
    private final ChatMessagePublisher publisher;

    @Async("chatTaskExecutor")
    public void process(Long userId, UUID requestId, Long conversationId, String query) {
        try {
            ChatAnswer answer = chatService.generateAnswer(conversationId, query);
            publisher.sendDone(userId, requestId, conversationId, answer);
        } catch (CustomException e) {
            publisher.sendError(userId, requestId, e.getErrorCode());
        } catch (Exception e) {
            log.error("챗봇 답변 생성 실패: userId={}, conversationId={}", userId, conversationId, e);
            publisher.sendError(userId, requestId, ErrorCode.CHATBOT_UNAVAILABLE);
        }
    }
}
