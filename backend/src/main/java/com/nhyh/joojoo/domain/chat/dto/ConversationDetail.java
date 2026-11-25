package com.nhyh.joojoo.domain.chat.dto;

import com.nhyh.joojoo.domain.chat.entity.ChatConversation;
import java.util.List;

/**
 * 대화 상세 조회 응답. 대화 정보와 해당 대화의 전체 메시지(시간순)를 담는다.
 * 메시지가 없는 대화는 messages 가 빈 배열이다.
 */
public record ConversationDetail(
    Long conversationId,
    String title,
    List<ConversationMessage> messages
) {

    public static ConversationDetail of(ChatConversation conversation, List<ConversationMessage> messages) {
        return new ConversationDetail(
                conversation.getId(),
                conversation.getTitle(),
                messages);
    }
}
