package com.nhyh.joojoo.domain.game.dto;

import java.util.List;

/** 출제된 퀴즈 문제 응답. */
public record QuestionResponse(
        Long questionId,
        Integer questionOrder,
        String question,
        List<ChoiceResponse> choices
) {
}
