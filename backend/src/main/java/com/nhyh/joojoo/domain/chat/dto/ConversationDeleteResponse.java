package com.nhyh.joojoo.domain.chat.dto;

/**
 * 대화 삭제 응답. 삭제한 대화의 식별자만 담는다.
 */
public record ConversationDeleteResponse(Long conversationId) {
}
