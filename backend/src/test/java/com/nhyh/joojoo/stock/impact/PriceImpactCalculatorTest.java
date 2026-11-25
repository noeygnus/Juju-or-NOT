package com.nhyh.joojoo.stock.impact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PriceImpactCalculatorTest {

    private static final PriceImpactProperties PROPS = new PriceImpactProperties(0.0005, 0.05, 0.98);

    @Test
    @DisplayName("순매수 20주면 임팩트 +1% (0.05%/주)")
    void 순매수_비례() {
        assertThat(PriceImpactCalculator.nextImpact(0.0, 20, PROPS)).isCloseTo(0.01, within(1e-12));
    }

    @Test
    @DisplayName("순매도는 음수 임팩트로 가격을 끌어내린다")
    void 순매도_음수() {
        assertThat(PriceImpactCalculator.nextImpact(0.0, -20, PROPS)).isCloseTo(-0.01, within(1e-12));
    }

    @Test
    @DisplayName("체결이 없으면 직전 임팩트가 틱마다 ×0.98 로 줄어든다")
    void 감쇠() {
        assertThat(PriceImpactCalculator.nextImpact(0.01, 0, PROPS)).isCloseTo(0.0098, within(1e-12));
    }

    @Test
    @DisplayName("체결이 끊기면 약 35틱 뒤 절반, 약 2분(120틱) 뒤 10% 미만으로 원래 궤적에 돌아온다")
    void 반감기() {
        double impact = PriceImpactCalculator.nextImpact(0.0, 20, PROPS);   // +1%
        for (int i = 0; i < 35; i++) {
            impact = PriceImpactCalculator.nextImpact(impact, 0, PROPS);
        }
        assertThat(impact).isBetween(0.0045, 0.0055);                        // 약 절반
        for (int i = 35; i < 120; i++) {
            impact = PriceImpactCalculator.nextImpact(impact, 0, PROPS);
        }
        assertThat(impact).isLessThan(0.001);                                // 처음(1%)의 10% 미만
    }

    @Test
    @DisplayName("아무리 몰려도 ±5% 를 넘지 않는다")
    void 상한_하한() {
        assertThat(PriceImpactCalculator.nextImpact(0.0, 1_000_000, PROPS)).isEqualTo(0.05);
        assertThat(PriceImpactCalculator.nextImpact(0.0, -1_000_000, PROPS)).isEqualTo(-0.05);
        assertThat(PriceImpactCalculator.nextImpact(0.05, 100, PROPS)).isEqualTo(0.05);
    }

    @Test
    @DisplayName("가격 = base × (1 + impact), 원 단위 반올림")
    void 가격_적용() {
        assertThat(PriceImpactCalculator.apply(10_000L, 0.01)).isEqualTo(10_100L);
        assertThat(PriceImpactCalculator.apply(10_000L, -0.05)).isEqualTo(9_500L);
        assertThat(PriceImpactCalculator.apply(10_000L, 0.0)).isEqualTo(10_000L);
        assertThat(PriceImpactCalculator.apply(82_100L, 0.00123)).isEqualTo(82_201L);   // 82,200.98 → 82,201
    }

    @Test
    @DisplayName("저가주라도 가격이 1원 아래로 내려가지 않는다")
    void 최소_1원() {
        assertThat(PriceImpactCalculator.apply(1L, -0.05)).isEqualTo(1L);
    }
}
