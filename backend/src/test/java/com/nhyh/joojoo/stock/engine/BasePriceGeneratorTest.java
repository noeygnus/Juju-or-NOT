package com.nhyh.joojoo.stock.engine;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class BasePriceGeneratorTest {

    private final BasePriceGenerator generator = new BasePriceGenerator();

    // open=100, high=120, low=90, close=110 → sigma = (120-90)*0.03 = 0.9
    private final Ohlcv bar = new Ohlcv(100, 120, 90, 110, 1_000);

    @Test
    @DisplayName("노이즈 0이면 진행도 0에서 시가, 진행도 1에서 종가로 수렴한다")
    void drift_convergesOpenToClose() {
        assertThat(generator.next(bar, 0.0, 0.0, 0.0).price()).isEqualTo(100); // 시가
        assertThat(generator.next(bar, 1.0, 0.0, 0.0).price()).isEqualTo(110); // 종가
        assertThat(generator.next(bar, 0.5, 0.0, 0.0).price()).isEqualTo(105); // 중간
    }

    @Test
    @DisplayName("노이즈가 아무리 커도 가격은 [저가, 고가] 안으로 clamp된다")
    void price_clampedWithinLowHigh() {
        // 큰 양의 가우시안 → 고가로 clamp
        assertThat(generator.next(bar, 0.0, 0.0, 100.0).price()).isEqualTo(120);
        // 큰 음의 가우시안 → 저가로 clamp
        assertThat(generator.next(bar, 0.0, 0.0, -100.0).price()).isEqualTo(90);
    }

    @Test
    @DisplayName("노이즈는 prevNoise*decay + gaussian*sigma 로 갱신된다")
    void noise_recurrence() {
        // prevNoise=2.0, gaussian=1.0 → 2.0*0.95 + 1.0*0.9 = 2.8
        PriceTick tick = generator.next(bar, 0.5, 2.0, 1.0);
        assertThat(tick.noise()).isCloseTo(2.8, within(1e-9));
        // drift(0.5)=105, +2.8 = 107.8 → round 108 (∈[90,120])
        assertThat(tick.price()).isEqualTo(108);
    }

    @Test
    @DisplayName("같은 입력이면 항상 같은 결과다(결정론)")
    void deterministic() {
        PriceTick a = generator.next(bar, 0.3, 1.5, -0.7);
        PriceTick b = generator.next(bar, 0.3, 1.5, -0.7);
        assertThat(a).isEqualTo(b);
    }
}
