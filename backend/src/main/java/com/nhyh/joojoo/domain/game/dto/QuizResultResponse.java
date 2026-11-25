package com.nhyh.joojoo.domain.game.dto;

/**
 * 게임 종료 결과의 문제별 풀이 내역. 사용자가 답한 문제만 포함된다.
 */
public record QuizResultResponse(
        Long gameQuizId,
        Integer questionOrder,
        String question,
        Integer selectedChoiceNo,
        String selectedChoice,
        Integer correctChoiceNo,
        String correctChoice,
        Boolean isCorrect,
        String explanation
) {
}
