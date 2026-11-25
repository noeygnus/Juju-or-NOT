package com.nhyh.joojoo.domain.chat.dto;

import com.nhyh.joojoo.domain.chat.entity.ChatMessage;
import com.nhyh.joojoo.domain.chat.entity.ChatMessageRole;
import java.time.Instant;

/**
 * 대화 상세 조회 응답의 메시지 1건. 사용자 질문(USER) 또는 챗봇 답변(ASSISTANT)을 담는다.
 * source 는 ASSISTANT 메시지에만 값이 있고 USER 는 null 이다.
 */
public record ConversationMessage(
    Long messageId,
    ChatMessageRole role,
    String content,
    String source,
    Instant createdAt
) {

    public static ConversationMessage from(ChatMessage message) {
        return new ConversationMessage(
                message.getId(),
                message.getRole(),
                message.getContent(),
                message.getSource(),
                message.getCreatedAt());
    }
}
