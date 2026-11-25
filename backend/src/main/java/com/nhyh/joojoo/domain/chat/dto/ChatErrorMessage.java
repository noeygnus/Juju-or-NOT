package com.nhyh.joojoo.domain.chat.dto;

import com.nhyh.joojoo.global.exception.ErrorCode;
import java.util.UUID;

/** ERROR 프레임: 처리 실패. 동일 구독 채널(/user/queue/chat)로 전달된다. */
public record ChatErrorMessage(
    String type,
    UUID requestId,
    String code,
    String message
) {

    private static final String TYPE = "ERROR";

    public static ChatErrorMessage of(UUID requestId, ErrorCode errorCode) {
        return new ChatErrorMessage(TYPE, requestId, errorCode.name(), errorCode.getMessage());
    }
}
