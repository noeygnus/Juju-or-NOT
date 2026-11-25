package com.nhyh.joojoo.domain.chat.dto;

/**
 * 대화하기 요청 접수 결과.
 * <ul>
 *   <li>신규 접수: existingAnswer=null, inProgress=false → 이후 AI 호출로 답변 생성</li>
 *   <li>멱등 재요청(답변 완료): existingAnswer 존재 → AI 재호출 없이 기존 답변 반환</li>
 *   <li>멱등 재요청(처리 중): inProgress=true → 원 요청이 답변을 전달하므로 재생성하지 않음</li>
 * </ul>
 */
public record ChatAcceptResult(
    Long conversationId,
    Long userMessageId,
    boolean newConversation,
    ChatAnswer existingAnswer,
    boolean inProgress
) {

    public static ChatAcceptResult accepted(Long conversationId, Long userMessageId, boolean newConversation) {
        return new ChatAcceptResult(conversationId, userMessageId, newConversation, null, false);
    }

    public static ChatAcceptResult duplicateDone(Long conversationId, Long userMessageId, ChatAnswer answer) {
        return new ChatAcceptResult(conversationId, userMessageId, false, answer, false);
    }

    public static ChatAcceptResult duplicateInProgress(Long conversationId, Long userMessageId) {
        return new ChatAcceptResult(conversationId, userMessageId, false, null, true);
    }

    /** 신규 접수 여부(멱등 재요청이 아니어서 AI 호출이 필요한 경우). */
    public boolean isNewRequest() {
        return existingAnswer == null && !inProgress;
    }
}
