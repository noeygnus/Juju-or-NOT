package com.nhyh.joojoo.domain.game.dto;

import java.time.Instant;
import java.util.List;

/** 게임 세션 시작 응답. */
public record GameSessionStartResponse(
        Long gameSessionId,
        String gameType,
        String status,
        Instant startedAt,
        List<QuestionResponse> questions
) {
}
