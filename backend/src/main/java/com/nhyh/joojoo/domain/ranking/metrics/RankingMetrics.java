package com.nhyh.joojoo.domain.ranking.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * 랭킹 읽기 스토어({@code RankingStore})의 조회 소요시간을 계측한다.
 *
 * <p>HTTP 전 구간을 재는 {@code http_server_requests_seconds}와 달리, <b>저장소 조회 자체</b>만
 * 떼어 잰다. 이 계층이 곧 Redis Sorted Set 으로 교체될 지점이라, {@code backend} 태그
 * ({@code rdb} → 이후 {@code redis})로 같은 패널에서 전환 전후를 A/B 비교하기 위한 것이다.
 *
 * <p>Micrometer Timer 는 Prometheus 로 노출될 때 이름 뒤에 {@code _seconds} 가 붙고,
 * {@link Timer.Builder#publishPercentileHistogram() 히스토그램 버킷}({@code _bucket})을 함께 내보내
 * Grafana 에서 {@code histogram_quantile(0.95, ...)} 로 p95/p99 를 계산할 수 있다.
 * <ul>
 *   <li>이름 {@code ranking.store.duration} → {@code ranking_store_duration_seconds}</li>
 *   <li>태그 {@code backend}: 저장 방식(rdb/redis) — A/B 비교 축</li>
 *   <li>태그 {@code op}: 조회 종류(board/my_ranking/my_history)</li>
 * </ul>
 */
@Component
public class RankingMetrics {

    private static final String METRIC_NAME = "ranking.store.duration";
    private static final String TAG_BACKEND = "backend";
    private static final String TAG_OP = "op";

    private final MeterRegistry registry;

    public RankingMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /**
     * 스토어 조회 하나를 실행하며 소요시간을 기록한다. 예외로 끝나도 시간은 기록된다(finally).
     *
     * @param backend 저장 방식 태그 값(예: {@code "rdb"}, {@code "redis"})
     * @param op      조회 종류 태그 값(예: {@code "board"}, {@code "my_ranking"}, {@code "my_history"})
     */
    public <T> T recordRead(String backend, String op, Supplier<T> read) {
        Timer.Sample sample = Timer.start(registry);
        try {
            return read.get();
        } finally {
            sample.stop(timer(backend, op));
        }
    }

    private Timer timer(String backend, String op) {
        return Timer.builder(METRIC_NAME)
                .description("랭킹 읽기 스토어 조회 소요시간(backend/op 별). Redis 전환 전후 A/B 비교용")
                .tag(TAG_BACKEND, backend)
                .tag(TAG_OP, op)
                .publishPercentileHistogram()
                .register(registry);
    }
}
