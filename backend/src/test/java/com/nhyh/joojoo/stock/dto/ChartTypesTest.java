package com.nhyh.joojoo.stock.dto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ChartTypesTest {

    @Test
    @DisplayName("DAY는 분봉(1/3/15)만 허용하고 시간봉·일봉은 불허한다")
    void day_allowsOnlyMinuteIntervals() {
        assertThat(Period.DAY.allows(Interval.MINUTE_1)).isTrue();
        assertThat(Period.DAY.allows(Interval.MINUTE_3)).isTrue();
        assertThat(Period.DAY.allows(Interval.MINUTE_15)).isTrue();
        assertThat(Period.DAY.allows(Interval.HOUR_1)).isFalse();
        assertThat(Period.DAY.allows(Interval.DAY_1)).isFalse();
    }

    @Test
    @DisplayName("WEEK는 시간봉·일봉만 허용하고 분봉은 불허한다")
    void week_allowsOnlyHourAndDay() {
        assertThat(Period.WEEK.allows(Interval.HOUR_1)).isTrue();
        assertThat(Period.WEEK.allows(Interval.DAY_1)).isTrue();
        assertThat(Period.WEEK.allows(Interval.MINUTE_1)).isFalse();
        assertThat(Period.WEEK.allows(Interval.MINUTE_3)).isFalse();
        assertThat(Period.WEEK.allows(Interval.MINUTE_15)).isFalse();
    }

    @Test
    @DisplayName("bucketMinutes는 봉 길이를 분으로 주고, 일봉은 0(하루 전체)이다")
    void bucketMinutes() {
        assertThat(Interval.MINUTE_1.getBucketMinutes()).isEqualTo(1);
        assertThat(Interval.MINUTE_3.getBucketMinutes()).isEqualTo(3);
        assertThat(Interval.MINUTE_15.getBucketMinutes()).isEqualTo(15);
        assertThat(Interval.HOUR_1.getBucketMinutes()).isEqualTo(60);
        assertThat(Interval.DAY_1.getBucketMinutes()).isZero();
        assertThat(Interval.DAY_1.isWholeDay()).isTrue();
        assertThat(Interval.HOUR_1.isWholeDay()).isFalse();
    }
}
