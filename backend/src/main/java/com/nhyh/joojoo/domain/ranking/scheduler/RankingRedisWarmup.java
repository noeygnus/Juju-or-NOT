package com.nhyh.joojoo.domain.ranking.scheduler;

import com.nhyh.joojoo.domain.ranking.repository.RankingSnapshotRepository;
import com.nhyh.joojoo.domain.ranking.store.RankingRedisStore;
import com.nhyh.joojoo.domain.ranking.writer.RankingEntry;
import com.nhyh.joojoo.domain.ranking.writer.RankingRedisWriter;
import java.time.LocalDate;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 기동 시 Redis 랭킹 콜드스타트 워밍업.
 *
 * <p>조회 백엔드가 {@code redis} 인데 Redis 가 비어 있으면(재시작·플러시 등) 다음 15분 적재까지 랭킹이 빈 채로
 * 보인다. 이를 막기 위해 <b>최신 RDB 스냅샷을 그대로 복사</b>해 채운다. 재계산이 아니라 복사라 순위가 튀지 않는다.
 *
 * <p>리더 게이트를 두지 않는다: 워밍업은 모든 인스턴스가 <b>동일한 최신 RDB 스냅샷</b>을 원본으로 삼아 같은 결과로
 * 수렴하므로(멤버 집합이 동일 → prune 도 동일) 동시 실행이 안전하고, 기동 시점의 리더 미선출 타이밍 문제도 피한다.
 * (뷰가 다를 수 있는 15분 재적재는 리더 1대만 수행한다 — {@code RankingSnapshotService} 참고.)
 */
@Slf4j
@Component
public class RankingRedisWarmup {

    private final boolean redisBackend;
    private final RankingRedisStore redisStore;
    private final RankingSnapshotRepository snapshotRepository;
    private final RankingRedisWriter redisWriter;

    public RankingRedisWarmup(RankingRedisStore redisStore,
                              RankingSnapshotRepository snapshotRepository,
                              RankingRedisWriter redisWriter,
                              @Value("${ranking.store.backend:rdb}") String backend) {
        this.redisStore = redisStore;
        this.snapshotRepository = snapshotRepository;
        this.redisWriter = redisWriter;
        this.redisBackend = "redis".equalsIgnoreCase(backend);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        if (!redisBackend) {
            return;   // 조회를 RDB 로 하면 Redis 워밍업 불필요(15분 적재가 알아서 채운다).
        }
        if (redisStore.hasData()) {
            log.info("Redis 랭킹이 이미 있어 워밍업을 건너뜁니다 [warmup-skip]");
            return;
        }
        LocalDate date = snapshotRepository.findLatestRankingDate().orElse(null);
        if (date == null) {
            log.info("RDB 랭킹 스냅샷이 없어 워밍업할 대상이 없습니다 [warmup-empty]");
            return;
        }
        List<RankingEntry> entries = snapshotRepository.findByRankingDate(date).stream()
                .map(s -> new RankingEntry(s.getUserId(), s.getProfit(), s.getReturnRate(),
                        s.getProfitRank(), s.getReturnRateRank()))
                .toList();
        redisWriter.writeAll(date, entries);
        log.info("Redis 랭킹 워밍업 완료 [{}] {}건", date, entries.size());
    }
}
