package com.nhyh.joojoo.domain.game.entity;

/**
 * 게임 세션 상태.
 * PLAYING(진행 중) -> FINISHED(종료) 로만 전이된다.
 */
public enum GameSessionStatus {
    PLAYING,
    FINISHED
}
