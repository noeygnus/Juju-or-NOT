package com.nhyh.joojoo.stock.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.CountAtBucket;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 시세 엔진 틱 간격 계측 검증. 실제 {@link PriceTickMetrics}에 {@link SimpleMeterRegistry}를 물려
 * {@code price.engine.tick.interval} 타이머 값을 직접 읽는다. 시각은 nanoTime 값을 직접 넣어 결정적으로 만든다.
 */
class PriceTickMetricsTest {

    private static final long SECOND = TimeUnit.SECONDS.toNanos(1);

    private SimpleMeterRegistry registry;
    private PriceTickMetrics metrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        metrics = new PriceTickMetrics(registry);
    }

    private Timer timer() {
        return registry.get("price.engine.tick.interval").timer();
    }

    @Test
    @DisplayName("첫 틱은 기준점만 잡고 기록하지 않으며, 이후 틱부터 직전 틱과의 간격을 기록한다")
    void 간격기록() {
        metrics.recordTickStart(10 * SECOND);
        assertThat(timer().count()).isZero();

        metrics.recordTickStart(11 * SECOND);          // 1초 간격(정상)
        metrics.recordTickStart(14 * SECOND);          // 3초 간격(스냅샷 등에 밀림)

        assertThat(timer().count()).isEqualTo(2);
        assertThat(timer().totalTime(TimeUnit.SECONDS)).isEqualTo(4.0);
        assertThat(timer().max(TimeUnit.SECONDS)).isEqualTo(3.0);
    }

    @Test
    @DisplayName("reset 후 첫 틱은 기록하지 않는다(폐장·리더 아님으로 건너뛴 공백이 간격에 섞이지 않음)")
    void 리셋후_첫틱제외() {
        metrics.recordTickStart(10 * SECOND);
        metrics.reset();                               // 폐장 등으로 틱 건너뜀
        metrics.recordTickStart(3_600 * SECOND);       // 1시간 뒤 재개

        assertThat(timer().count()).isZero();

        metrics.recordTickStart(3_601 * SECOND);
        assertThat(timer().count()).isEqualTo(1);
        assertThat(timer().max(TimeUnit.SECONDS)).isEqualTo(1.0);
    }

    @Test
    @DisplayName("SLO 버킷 1.5초가 있어 밀린 틱(1.5초 초과) 수를 셀 수 있다")
    void 밀린틱_카운트() {
        metrics.recordTickStart(0);
        metrics.recordTickStart(SECOND);               // 1초 → le=1.5 안
        metrics.recordTickStart(4 * SECOND);           // 3초 → le=1.5 밖

        CountAtBucket slo = Arrays.stream(timer().takeSnapshot().histogramCounts())
                .filter(b -> b.bucket(TimeUnit.MILLISECONDS) == 1500.0)
                .findFirst()
                .orElseThrow();
        assertThat(slo.count()).isEqualTo(1.0);
        assertThat(timer().count() - (long) slo.count()).isEqualTo(1);
    }
}
