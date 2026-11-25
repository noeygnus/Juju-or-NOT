package com.nhyh.joojoo.domain.chat.dto;

import com.nhyh.joojoo.domain.chat.entity.ChatConversation;
import java.time.Instant;

/**
 * 대화 목록 조회 응답의 원소. 대화 요약(제목/시각)만 담는다.
 * updatedAt 은 마지막 메시지 시각으로, 목록 정렬 기준이다.
 */
public record ConversationSummary(
    Long conversationId,
    String title,
    Instant createdAt,
    Instant updatedAt
) {

    public static ConversationSummary from(ChatConversation conversation) {
        return new ConversationSummary(
                conversation.getId(),
                conversation.getTitle(),
                conversation.getCreatedAt(),
                conversation.getUpdatedAt());
    }
}
