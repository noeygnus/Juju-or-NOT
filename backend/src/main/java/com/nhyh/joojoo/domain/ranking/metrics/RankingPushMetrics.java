package com.nhyh.joojoo.domain.ranking.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/**
 * 랭킹 실시간 push 가 "매분 00초" 기준에서 얼마나 늦게 시작됐는지 계측한다.
 *
 * <p>조회 소요시간을 재는 {@link RankingMetrics}와 달리, <b>실행이 예정 시각에서 벗어난 정도</b>만 잰다.
 * 스케줄러가 {@code fixedDelay}(직전 실행 종료 + 60초)라 정시와 무관하게 밀리는 것을 수치로 확인하고,
 * 이후 cron 전환·스케줄러 스레드풀 증설의 효과를 같은 지표로 A/B 비교하기 위한 것이다.
 *
 * <ul>
 *   <li>이름 {@code ranking.push.delay} → {@code ranking_push_delay_seconds}</li>
 *   <li>{@link Timer.Builder#publishPercentileHistogram() 히스토그램 버킷}을 함께 내보내
 *       Grafana 에서 {@code histogram_quantile(0.95, ...)} 로 p95/p99 를 계산할 수 있다.</li>
 * </ul>
 *
 * <p>게임 시각은 실제 시각과 1:1 이므로({@code GameClock}) 분 경계 기준 오프셋이 곧 실제 지연이다.
 * {@code fixedDelay} 상태에서는 지연이 최대 59초까지 나올 수 있어 버킷 상한을 60초로 잡는다.
 */
@Component
public class RankingPushMetrics {

    private static final String METRIC_NAME = "ranking.push.delay";

    private final Timer delayTimer;

    public RankingPushMetrics(MeterRegistry registry) {
        this.delayTimer = Timer.builder(METRIC_NAME)
                .description("랭킹 실시간 push 가 매분 00초 기준에서 늦어진 정도. 스케줄 방식 전후 A/B 비교용")
                .publishPercentileHistogram()
                .minimumExpectedValue(Duration.ofMillis(10))
                .maximumExpectedValue(Duration.ofSeconds(60))
                .register(registry);
    }

    /**
     * push 시작 시각을 직전 분 경계와 비교해 지연으로 기록한다.
     *
     * @param pushStartedAt 랭킹 계산·발행을 시작한 시각
     */
    public void recordDelay(ZonedDateTime pushStartedAt) {
        ZonedDateTime minuteStart = pushStartedAt.truncatedTo(ChronoUnit.MINUTES);
        delayTimer.record(Duration.between(minuteStart, pushStartedAt));
    }
}
