package com.nhyh.joojoo.domain.chat.dto;

import java.time.Instant;
import java.util.UUID;

/** DONE 프레임: 답변 생성 완료. messageId 는 새로 저장된 ASSISTANT 메시지 id. */
public record ChatDoneMessage(
    String type,
    UUID requestId,
    Long conversationId,
    Long messageId,
    String content,
    String source,
    Instant createdAt
) {

    private static final String TYPE = "DONE";

    public static ChatDoneMessage of(UUID requestId, Long conversationId, ChatAnswer answer) {
        return new ChatDoneMessage(TYPE, requestId, conversationId,
                answer.messageId(), answer.content(), answer.source(), answer.createdAt());
    }
}
