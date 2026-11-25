package com.nhyh.joojoo.stock.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class EngineStateTest {

    private final EngineState state = new EngineState();

    private final Instant m1 = Instant.parse("2026-09-14T09:00:00Z");
    private final Instant m2 = Instant.parse("2026-09-14T09:01:00Z");

    @Test
    @DisplayName("첫 틱은 완성 봉 없이 진행 중 1분봉을 시작한다")
    void firstTick_startsLiveBar() {
        Optional<CompletedMinute> completed = state.recordTick(1L, m1, 100, 10);

        assertThat(completed).isEmpty();
        assertThat(state.currentMinuteBar(1L)).contains(new Ohlcv(100, 100, 100, 100, 10));
    }

    @Test
    @DisplayName("같은 분의 틱들은 고가=max·저가=min·종가=마지막·거래량=합으로 집계된다")
    void sameMinute_aggregates() {
        state.recordTick(1L, m1, 100, 10);
        state.recordTick(1L, m1, 120, 5);
        state.recordTick(1L, m1, 90, 7);

        assertThat(state.currentMinuteBar(1L)).contains(new Ohlcv(100, 120, 90, 90, 22));
    }

    @Test
    @DisplayName("분이 바뀌면 직전 완성 봉을 반환하고 진행 중 봉은 새 분으로 바뀐다")
    void minuteRollover_returnsCompleted() {
        state.recordTick(1L, m1, 100, 10);
        state.recordTick(1L, m1, 110, 5); // m1: o100 h110 l100 c110 v15

        Optional<CompletedMinute> completed = state.recordTick(1L, m2, 108, 3);

        assertThat(completed).contains(new CompletedMinute(1L, m1, new Ohlcv(100, 110, 100, 110, 15)));
        assertThat(state.currentMinuteBar(1L)).contains(new Ohlcv(108, 108, 108, 108, 3));
    }

    @Test
    @DisplayName("데이터가 없는 종목의 진행 중 봉은 empty")
    void unknownStock_empty() {
        assertThat(state.currentMinuteBar(999L)).isEmpty();
    }

    @Test
    @DisplayName("노이즈는 종목별로 기본 0이며 설정/조회된다")
    void noise_defaultAndSet() {
        assertThat(state.noise(1L)).isZero();

        state.setNoise(1L, 4.2);

        assertThat(state.noise(1L)).isEqualTo(4.2);
    }

    @Test
    @DisplayName("종목별 상태는 서로 독립이다")
    void perStock_isolated() {
        state.recordTick(1L, m1, 100, 10);
        state.recordTick(2L, m1, 200, 20);

        assertThat(state.currentMinuteBar(1L)).contains(new Ohlcv(100, 100, 100, 100, 10));
        assertThat(state.currentMinuteBar(2L)).contains(new Ohlcv(200, 200, 200, 200, 20));
    }
}
