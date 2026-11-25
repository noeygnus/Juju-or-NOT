package com.nhyh.joojoo.domain.game.dto;

/** 퀴즈 선지 응답. */
public record ChoiceResponse(
        Long choiceId,
        Integer choiceNo,
        String content
) {
}
