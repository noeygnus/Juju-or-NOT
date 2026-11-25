package com.nhyh.joojoo.domain.game.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class QuizCategoryTest {

    @Test
    @DisplayName("유효한 카테고리 문자열은 대소문자 무관하게 변환된다")
    void from_유효값() {
        assertThat(QuizCategory.from("ECONOMY")).isEqualTo(QuizCategory.ECONOMY);
        assertThat(QuizCategory.from("entertainment")).isEqualTo(QuizCategory.ENTERTAINMENT);
    }

    @Test
    @DisplayName("지원하지 않는 카테고리 문자열이면 INVALID_GAME_TYPE 예외를 던진다")
    void from_잘못된값() {
        assertThatThrownBy(() -> QuizCategory.from("SPORTS"))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_GAME_TYPE);
    }

    @Test
    @DisplayName("null 이면 INVALID_GAME_TYPE 예외를 던진다")
    void from_null() {
        assertThatThrownBy(() -> QuizCategory.from(null))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_GAME_TYPE);
    }

    @Test
    @DisplayName("카테고리는 대응하는 게임 유형으로 매핑된다")
    void toGameType_매핑() {
        assertThat(QuizCategory.ECONOMY.toGameType()).isEqualTo(GameType.ECONOMY_RUNNING_QUIZ);
        assertThat(QuizCategory.ENTERTAINMENT.toGameType()).isEqualTo(GameType.ENTERTAINMENT_RUNNING_QUIZ);
    }
}
