package com.nhyh.joojoo.domain.game.entity;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;

/**
 * 퀴즈 카테고리. 게임 시작 시 클라이언트가 선택하는 값이며 퀴즈 출제 대상을 구분한다.
 */
public enum QuizCategory {
    ECONOMY(GameType.ECONOMY_RUNNING_QUIZ),
    ENTERTAINMENT(GameType.ENTERTAINMENT_RUNNING_QUIZ);

    private final GameType gameType;

    QuizCategory(GameType gameType) {
        this.gameType = gameType;
    }

    /**
     * 쿼리 파라미터 등 외부 문자열을 카테고리로 변환한다.
     * 알 수 없는 값이면 지원하지 않는 게임 타입으로 처리한다.
     */
    public static QuizCategory from(String value) {
        if (value == null) {
            throw new CustomException(ErrorCode.INVALID_GAME_TYPE);
        }
        try {
            return QuizCategory.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CustomException(ErrorCode.INVALID_GAME_TYPE);
        }
    }

    /**
     * 이 카테고리에 대응하는 게임 유형을 반환한다.
     */
    public GameType toGameType() {
        return gameType;
    }
}
