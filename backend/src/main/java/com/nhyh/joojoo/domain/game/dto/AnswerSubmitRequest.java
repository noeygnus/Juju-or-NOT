package com.nhyh.joojoo.domain.game.dto;

/**
 * 러닝 퀴즈 게임 답안 제출 요청. userId 는 요청에 포함하지 않고 인증 정보에서 식별한다.
 */
public record AnswerSubmitRequest(
        Long gameQuizId,
        Integer questionOrder,
        Integer selectedChoiceNo
) {
}
