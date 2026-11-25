package com.nhyh.joojoo.stock.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class VolumeSplitterTest {

    private final VolumeSplitter splitter = new VolumeSplitter();

    @Test
    @DisplayName("분배 합은 항상 total과 정확히 일치한다(보존)")
    void sum_isConserved() {
        assertThat(sum(splitter.split(15_234_000, 15, new Random(1)))).isEqualTo(15_234_000);
        assertThat(sum(splitter.split(1, 15, new Random(2)))).isEqualTo(1);
        assertThat(sum(splitter.split(999_999_999L, 15, new Random(3)))).isEqualTo(999_999_999L);
    }

    @Test
    @DisplayName("요청한 조각 수만큼 배열을 만든다")
    void length_matchesParts() {
        assertThat(splitter.split(1000, 15, new Random(1))).hasSize(15);
        assertThat(splitter.split(1000, 1, new Random(1))).hasSize(1);
    }

    @Test
    @DisplayName("total이 0이면 모두 0이다")
    void zeroTotal_allZero() {
        long[] out = splitter.split(0, 15, new Random(1));
        assertThat(out).containsOnly(0L);
    }

    @Test
    @DisplayName("각 조각은 음수가 아니다")
    void parts_nonNegative() {
        long[] out = splitter.split(15_234_000, 15, new Random(42));
        assertThat(Arrays.stream(out).allMatch(v -> v >= 0)).isTrue();
    }

    @Test
    @DisplayName("같은 시드면 같은 분배다(결정론)")
    void deterministic_withSeed() {
        assertThat(splitter.split(1_000_000, 15, new Random(7)))
                .containsExactly(splitter.split(1_000_000, 15, new Random(7)));
    }

    @Test
    @DisplayName("parts가 0 이하이면 빈 배열이다")
    void nonPositiveParts_empty() {
        assertThat(splitter.split(1000, 0, new Random(1))).isEmpty();
    }

    private long sum(long[] arr) {
        return Arrays.stream(arr).sum();
    }
}
