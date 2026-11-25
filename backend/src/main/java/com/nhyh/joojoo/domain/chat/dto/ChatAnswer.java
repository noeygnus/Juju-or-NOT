package com.nhyh.joojoo.domain.chat.dto;

import java.time.Instant;

/** 챗봇 답변(ASSISTANT 메시지) 결과. DONE 프레임 구성에 사용한다. */
public record ChatAnswer(
    Long messageId,
    String content,
    String source,
    Instant createdAt
) {
}
