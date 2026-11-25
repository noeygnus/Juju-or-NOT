package com.nhyh.joojoo.domain.game.repository;

/**
 * 문제별 글로벌 오답률 집계 결과. (답안을 제출한 건 기준)
 */
public interface QuizWrongRateProjection {
    Long getGameQuizId();

    long getAnsweredCount();

    long getWrongCount();
}
