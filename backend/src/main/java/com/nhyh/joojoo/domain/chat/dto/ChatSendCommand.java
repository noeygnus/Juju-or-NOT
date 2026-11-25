package com.nhyh.joojoo.domain.chat.dto;

import java.util.UUID;

/**
 * 대화하기 요청(서비스 입력).
 * conversationId 가 null 이면 새 대화를 생성한다. requestId 는 멱등성 키다.
 */
public record ChatSendCommand(
    Long conversationId,
    UUID requestId,
    String query
) {
}
