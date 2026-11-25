package com.nhyh.joojoo.stock.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

/**
 * 시세 엔진 틱({@code PriceEngine.tick})이 <b>직전 틱 시작으로부터 몇 초 뒤에 시작됐는지</b>(틱 간격)를 계측한다.
 *
 * <p>틱은 {@code fixedDelay = 1000} 이라 정상이면 간격이 약 1초(1초 + 틱 실행시간)다. 모든 {@code @Scheduled}
 * 작업이 스케줄러 스레드를 공유하므로, 다른 작업(예: 15분 랭킹 스냅샷)이 스레드를 잡고 있으면 틱이 그만큼
 * 늦게 시작되어 간격이 벌어진다. 스케줄러 스레드풀 증설 전후를 이 지표로 A/B 비교하기 위한 것이다.
 *
 * <ul>
 *   <li>이름 {@code price.engine.tick.interval} → {@code price_engine_tick_interval_seconds}</li>
 *   <li>{@link Timer.Builder#publishPercentileHistogram() 히스토그램 버킷}을 함께 내보내
 *       Grafana 에서 {@code histogram_quantile(0.99, ...)} 로 p99 를 계산할 수 있다.</li>
 *   <li>SLO 버킷 {@code le="1.5"} 를 고정으로 두어, 1.5초를 넘긴(밀린) 틱 수를
 *       {@code _count - _bucket{le="1.5"}} 로 바로 셀 수 있다.</li>
 * </ul>
 *
 * <p>폐장·리더 아님 등으로 틱을 건너뛴 구간은 간격에 섞이지 않도록 {@link #reset()} 으로 기준점을 지운다
 * (재개 후 첫 틱은 기록하지 않는다). 기준 시각은 벽시계가 아닌 {@link System#nanoTime()} 단조 시계를 쓴다.
 *
 * <p>호출부는 틱 하나뿐이고, 같은 {@code @Scheduled} 메서드는 겹쳐 실행되지 않으므로(스레드풀을 늘려도 동일)
 * 기준점 필드는 단일 스레드에서만 접근된다.
 */
@Component
public class PriceTickMetrics {

    private static final String METRIC_NAME = "price.engine.tick.interval";
    private static final long NO_PREVIOUS_TICK = -1L;

    private final Timer intervalTimer;
    private long lastTickStartedNanos = NO_PREVIOUS_TICK;

    public PriceTickMetrics(MeterRegistry registry) {
        this.intervalTimer = Timer.builder(METRIC_NAME)
                .description("시세 엔진 틱 간격(직전 틱 시작 → 이번 틱 시작). 정상 약 1초. 스케줄러 스레드 경합 A/B 비교용")
                .publishPercentileHistogram()
                .serviceLevelObjectives(Duration.ofMillis(1500))
                .minimumExpectedValue(Duration.ofMillis(500))
                .maximumExpectedValue(Duration.ofSeconds(30))
                .register(registry);
    }

    /**
     * 이번 틱 시작 시각을 받아 직전 틱과의 간격을 기록하고 기준점을 갱신한다. 직전 틱이 없으면 기준점만 잡는다.
     *
     * @param tickStartedNanos 틱 시작 시각({@link System#nanoTime()})
     */
    public void recordTickStart(long tickStartedNanos) {
        if (lastTickStartedNanos != NO_PREVIOUS_TICK) {
            intervalTimer.record(tickStartedNanos - lastTickStartedNanos, TimeUnit.NANOSECONDS);
        }
        lastTickStartedNanos = tickStartedNanos;
    }

    /** 틱을 건너뛴 경우(폐장·리더 아님 등) 기준점을 지워, 재개 후 첫 간격이 공백 시간으로 오염되지 않게 한다. */
    public void reset() {
        lastTickStartedNanos = NO_PREVIOUS_TICK;
    }
}
