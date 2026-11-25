package com.nhyh.joojoo.domain.game.dto;

import java.time.Instant;
import java.util.List;

/**
 * 게임 종료 결과. 서버가 저장된 답안 기록으로 집계한 정답/오답 수와 최종 보상,
 * 문제별 풀이 내역을 함께 전달한다.
 */
public record GameFinishResponse(
        Long gameSessionId,
        String gameType,
        String status,
        Instant startedAt,
        Instant finishedAt,
        int correctCount,
        int wrongCount,
        int collectedCoinCount,
        int collectedMoneyBagCount,
        int collisionCount,
        long totalReward,
        List<QuizResultResponse> quizResults
) {
}
