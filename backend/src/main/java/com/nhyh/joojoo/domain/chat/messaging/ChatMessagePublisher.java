package com.nhyh.joojoo.domain.chat.messaging;

import com.nhyh.joojoo.domain.chat.dto.ChatAnswer;
import com.nhyh.joojoo.domain.chat.dto.ChatDoneMessage;
import com.nhyh.joojoo.domain.chat.dto.ChatErrorMessage;
import com.nhyh.joojoo.domain.chat.dto.ChatStartMessage;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.messaging.UserMessageRelay;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 챗봇 응답(START/DONE/ERROR)을 해당 사용자 개인 큐로 전송한다.
 *
 * <p>STOMP user destination({@code /user/queue/chat})으로 보내며, 라우팅 키는 CONNECT 시
 * {@code StompAuthChannelInterceptor}가 세션에 심은 principal 이름(= userId 문자열)이다.
 *
 * <p>답변(DONE)은 질문을 받은 인스턴스에서 수십 초 뒤에 만들어지므로 그사이 사용자가 다른 인스턴스로 재연결했을 수 있다
 * (Blue-Green 전환). 그래서 {@link UserMessageRelay}로 Redis 를 거쳐, 세션을 가진 인스턴스가 전달하게 한다.
 */
@Component
@RequiredArgsConstructor
public class ChatMessagePublisher {

    /** relay 가 convertAndSendToUser 로 앞에 /user/{userId} 를 붙이므로 여기선 /queue 이하만 지정한다. */
    private static final String DESTINATION = "/queue/chat";

    private final UserMessageRelay userMessageRelay;

    public void sendStart(Long userId, UUID requestId, Long conversationId, Long messageId) {
        send(userId, ChatStartMessage.of(requestId, conversationId, messageId));
    }

    public void sendDone(Long userId, UUID requestId, Long conversationId, ChatAnswer answer) {
        send(userId, ChatDoneMessage.of(requestId, conversationId, answer));
    }

    public void sendError(Long userId, UUID requestId, ErrorCode errorCode) {
        send(userId, ChatErrorMessage.of(requestId, errorCode));
    }

    private void send(Long userId, Object payload) {
        userMessageRelay.sendToUser(userId, DESTINATION, payload);
    }
}
