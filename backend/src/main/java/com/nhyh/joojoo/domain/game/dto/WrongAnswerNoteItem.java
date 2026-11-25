package com.nhyh.joojoo.domain.game.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * 오답노트 항목. 퀴즈 단위로 유일하며, 같은 문제를 여러 번 틀리면 최신 오답으로 갱신되고 wrongCount 가 누적된다.
 */
public record WrongAnswerNoteItem(
        Long wrongAnswerNoteId,
        Long gameQuizId,
        String question,
        Integer correctChoiceNo,
        String correctChoiceContent,
        Integer userAnswerNo,
        String userAnswerContent,
        String explanation,
        BigDecimal wrongRate,
        Instant wrongAt,
        Integer wrongCount
) {
}
