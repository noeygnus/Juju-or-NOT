package com.nhyh.joojoo.domain.game.dto;

/**
 * 오답노트 정렬 기준. 정의되지 않은 값이 들어오면 기본값 LATEST 로 폴백한다.
 */
public enum WrongAnswerNoteSort {
    LATEST,             // 최근 오답순 (제출 시각 내림차순)
    OLDEST,             // 오래된 오답순 (제출 시각 오름차순)
    HIGHEST_WRONG_RATE; // 오답률 높은 순 (글로벌 오답률 내림차순)

    public static WrongAnswerNoteSort from(String value) {
        if (value == null) {
            return LATEST;
        }
        try {
            return WrongAnswerNoteSort.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return LATEST;
        }
    }
}
