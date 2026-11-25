package com.nhyh.joojoo.domain.chat.dto;

/**
 * 대화 전체 삭제 응답. 실제로 삭제된 대화 수를 담는다.
 */
public record ConversationBulkDeleteResponse(int deletedCount) {
}
