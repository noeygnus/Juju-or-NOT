package com.nhyh.joojoo.stock.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PriceEngineTest {

    @Test
    @DisplayName("60초 틱 증분의 합은 그 분의 총거래량(target)과 정확히 일치한다")
    void volumeDelta_sumsToTarget() {
        assertVolumeConserved(1_234_567);
        assertVolumeConserved(7);            // 초 수(60)보다 작은 소량
        assertVolumeConserved(0);            // 거래량 0
        assertVolumeConserved(999_999_999L);
    }

    @Test
    @DisplayName("각 초의 증분은 음수가 아니다")
    void volumeDelta_nonNegative() {
        for (int s = 0; s < 60; s++) {
            assertThat(PriceEngine.volumeDeltaFor(1_234_567, s)).isGreaterThanOrEqualTo(0);
        }
    }

    private void assertVolumeConserved(long target) {
        long sum = 0;
        for (int s = 0; s < 60; s++) {
            sum += PriceEngine.volumeDeltaFor(target, s);
        }
        assertThat(sum).isEqualTo(target);
    }

    @Test
    @DisplayName("back-adjust: 각 봉의 조정 시가는 직전 봉의 조정 종가와 이어진다(갭 제거)")
    void backAdjust_bridgesOvernightGap() {
        List<Ohlcv> raw = List.of(
                new Ohlcv(10_000, 10_800, 9_900, 10_500, 100),   // 종가 10,500
                new Ohlcv(11_000, 11_200, 10_700, 10_800, 200),  // 시가 11,000 (갭 +500)
                new Ohlcv(10_000, 10_100, 9_500, 9_800, 300));   // 시가 10,000 (갭 -800)

        List<Ohlcv> adj = PriceEngine.backAdjust(raw);

        for (int i = 1; i < adj.size(); i++) {
            assertThat(adj.get(i).open())
                    .as("봉 %d 조정 시가 = 봉 %d 조정 종가", i, i - 1)
                    .isEqualTo(adj.get(i - 1).close());
        }
    }

    @Test
    @DisplayName("back-adjust: 첫 봉은 원본 그대로, 일중 등락률(%)과 O/H/L/C 순서는 보존된다")
    void backAdjust_preservesFirstBarAndIntradayReturns() {
        List<Ohlcv> raw = List.of(
                new Ohlcv(10_000, 10_800, 9_900, 10_500, 100),
                new Ohlcv(11_000, 11_200, 10_700, 10_800, 200));

        List<Ohlcv> adj = PriceEngine.backAdjust(raw);

        // 첫 봉(factor=1)은 원본과 동일
        assertThat(adj.get(0)).isEqualTo(raw.get(0));

        // 2번째 봉의 일중 등락률(open→close)은 원본과 동일하게 보존
        Ohlcv r = raw.get(1), a = adj.get(1);
        double rawReturn = (double) r.close() / r.open();
        double adjReturn = (double) a.close() / a.open();
        assertThat(adjReturn).isCloseTo(rawReturn, within(1e-3));

        // 거래량은 조정하지 않는다 + O/H/L/C 대소 관계 유지
        assertThat(a.volume()).isEqualTo(r.volume());
        assertThat(a.high()).isGreaterThanOrEqualTo(a.low());
        assertThat(a.high()).isGreaterThanOrEqualTo(Math.max(a.open(), a.close()));
        assertThat(a.low()).isLessThanOrEqualTo(Math.min(a.open(), a.close()));
    }
}
