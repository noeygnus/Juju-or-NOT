package com.nhyh.joojoo.domain.ranking.store;

import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 조회 API 가 실제로 쓰는 랭킹 스토어. 피처플래그 {@code ranking.store.backend}(rdb|redis)로 읽기 대상을 고른다.
 *
 * <p>기본값은 {@code rdb} 라 플래그를 켜기 전엔 동작이 그대로다. {@code redis} 로 바꿔 배포하면 조회가
 * {@link RankingRedisStore}로 가고, 계측 태그가 {@code backend=redis}로 찍혀 같은 대시보드에서 rdb 와 A/B 비교된다.
 * (선택은 기동 시 1회 고정 — 전환은 프로퍼티 변경 후 재배포로 한다.)
 */
@Slf4j
@Component
@Primary
public class RoutingRankingStore implements RankingStore {

    private final RankingStore active;

    public RoutingRankingStore(RankingSnapshotRdbStore rdbStore, RankingRedisStore redisStore,
                               @Value("${ranking.store.backend:rdb}") String backend) {
        boolean useRedis = "redis".equalsIgnoreCase(backend);
        this.active = useRedis ? redisStore : rdbStore;
        log.info("랭킹 조회 백엔드 = {}", useRedis ? "redis" : "rdb");
    }

    @Override
    public boolean hasData() {
        return active.hasData();
    }

    @Override
    public RankingPage getRankings(RankingType type, String nickname, int page, int size) {
        return active.getRankings(type, nickname, page, size);
    }

    @Override
    public Optional<RankingRow> getMyRanking(RankingType type, Long userId) {
        return active.getMyRanking(type, userId);
    }

    @Override
    public List<RankHistoryPoint> getMyRankHistory(RankingType type, Long userId,
                                                   LocalDate from, LocalDate to) {
        return active.getMyRankHistory(type, userId, from, to);
    }
}
