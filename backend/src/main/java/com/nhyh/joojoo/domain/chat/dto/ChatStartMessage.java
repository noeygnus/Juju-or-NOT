package com.nhyh.joojoo.domain.chat.dto;

import java.util.UUID;

/** START 프레임: 요청 접수 완료(즉시 전송). messageId 는 방금 저장된 USER 메시지 id. */
public record ChatStartMessage(
    String type,
    UUID requestId,
    Long conversationId,
    Long messageId
) {

    private static final String TYPE = "START";

    public static ChatStartMessage of(UUID requestId, Long conversationId, Long messageId) {
        return new ChatStartMessage(TYPE, requestId, conversationId, messageId);
    }
}
