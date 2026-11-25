package com.nhyh.joojoo.domain.game.dto;

/**
 * 답안 제출 결과. 서버가 채점한 정답 여부와 정답 선지·해설을 함께 전달한다.
 */
public record AnswerSubmitResponse(
        Long gameSessionId,
        Long gameQuizId,
        Integer questionOrder,
        Integer selectedChoiceNo,
        Boolean isCorrect,
        Integer correctChoiceNo,
        String correctChoice,
        String explanation
) {
}
