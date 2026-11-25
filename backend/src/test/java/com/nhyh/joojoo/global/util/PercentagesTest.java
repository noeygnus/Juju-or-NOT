package com.nhyh.joojoo.global.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PercentagesTest {

    @Test
    @DisplayName("(분자/분모)×100 을 소수 2자리로 반올림한다")
    void 소수_2자리_반올림() {
        // (82200-80000)/80000*100 = 2.75
        assertThat(Percentages.percent(2_200, 80_000)).isEqualByComparingTo("2.75");
        // (188700-189700)/189700*100 = -0.527... → -0.53
        assertThat(Percentages.percent(-1_000, 189_700)).isEqualByComparingTo("-0.53");
    }

    @Test
    @DisplayName("분모가 0이면 0을 반환한다")
    void 분모_0() {
        assertThat(Percentages.percent(123, 0)).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
