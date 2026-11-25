package com.nhyh.joojoo.domain.ranking.store;

import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import com.nhyh.joojoo.domain.ranking.metrics.RankingMetrics;
import com.nhyh.joojoo.domain.ranking.writer.RankingRedisWriter;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 랭킹을 Redis(Sorted Set + Hash)에서 읽는 구현. {@link RankingSnapshotRdbStore}의 읽기 전용 대체다.
 *
 * <p>ZSET score = 배치가 매긴 순위라, {@code ZRANGE}(순위 오름차순)로 페이지를 뽑고 {@code ZSCORE}로 내 순위를
 * 바로 얻는다. 표시데이터는 HASH({@code :rows})에서 꺼내므로 조회 시 DB 를 타지 않는다.
 *
 * <p>ZSET 이 못 하는 두 가지는 RDB 로 위임한다(하이브리드): <b>닉네임 부분일치 검색</b>과 <b>과거 날짜별 순위 이력</b>.
 * 위임 경로는 {@link RankingSnapshotRdbStore}가 스스로 {@code backend=rdb}로 계측하므로 여기서 다시 재지 않는다.
 */
@Component
@RequiredArgsConstructor
public class RankingRedisStore implements RankingStore {

    private static final String BACKEND = "redis";

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final RankingSnapshotRdbStore rdbStore;
    private final RankingMetrics rankingMetrics;

    @Override
    public boolean hasData() {
        return Boolean.TRUE.equals(redis.hasKey(RankingRedisWriter.LATEST_KEY));
    }

    @Override
    public RankingPage getRankings(RankingType type, String nickname, int page, int size) {
        // 부분일치 검색은 ZSET 이 못 하므로 RDB 로 위임한다.
        if (nickname != null && !nickname.isBlank()) {
            return rdbStore.getRankings(type, nickname, page, size);
        }
        return rankingMetrics.recordRead(BACKEND, "board", () -> {
            String date = latestDate();
            String zkey = zsetKey(date, type);
            long total = zcard(zkey);
            long start = (long) page * size;
            long end = start + size - 1;
            Set<TypedTuple<String>> tuples = redis.opsForZSet().rangeWithScores(zkey, start, end);
            List<RankingRow> rows = toRows(rowsKey(date), tuples);
            int totalPages = size == 0 ? 0 : (int) Math.ceil((double) total / size);
            return new RankingPage(rows, page, size, totalPages, total);
        });
    }

    @Override
    public Optional<RankingRow> getMyRanking(RankingType type, Long userId) {
        return rankingMetrics.recordRead(BACKEND, "my_ranking", () -> {
            String date = latestDateOrNull();
            if (date == null) {
                return Optional.empty();
            }
            String member = String.valueOf(userId);
            Double score = redis.opsForZSet().score(zsetKey(date, type), member);
            if (score == null) {
                return Optional.empty();
            }
            Object json = redis.opsForHash().get(rowsKey(date), member);
            if (json == null) {
                return Optional.empty();
            }
            RankingRedisWriter.RowValue v = deserialize((String) json);
            return Optional.of(new RankingRow(
                    score.intValue(), v.characterId(), v.nickname(), v.profit(), v.returnRate()));
        });
    }

    @Override
    public List<RankHistoryPoint> getMyRankHistory(RankingType type, Long userId,
                                                   LocalDate from, LocalDate to) {
        // 과거 날짜별 순위는 Redis 에 최신 스냅샷만 있으므로 RDB 로 위임한다.
        return rdbStore.getMyRankHistory(type, userId, from, to);
    }

    /** ZSET 페이지(순위 오름차순 튜플)를 표시데이터(HASH)와 합쳐 행으로 만든다. HMGET 으로 표시데이터를 일괄 조회한다. */
    private List<RankingRow> toRows(String rowsKey, Set<TypedTuple<String>> tuples) {
        if (tuples == null || tuples.isEmpty()) {
            return List.of();
        }
        List<String> members = new ArrayList<>(tuples.size());
        List<Integer> ranks = new ArrayList<>(tuples.size());
        for (TypedTuple<String> t : tuples) {
            members.add(t.getValue());
            ranks.add(t.getScore() == null ? 0 : t.getScore().intValue());
        }
        List<Object> jsons = redis.opsForHash().multiGet(rowsKey, new ArrayList<>(members));
        List<RankingRow> rows = new ArrayList<>(members.size());
        for (int i = 0; i < members.size(); i++) {
            Object json = jsons.get(i);
            if (json == null) {
                continue;   // 표시데이터가 없으면(정합 깨짐) 그 행은 건너뛴다.
            }
            RankingRedisWriter.RowValue v = deserialize((String) json);
            rows.add(new RankingRow(ranks.get(i), v.characterId(), v.nickname(), v.profit(), v.returnRate()));
        }
        return rows;
    }

    private RankingRedisWriter.RowValue deserialize(String json) {
        return objectMapper.readValue(json, RankingRedisWriter.RowValue.class);
    }

    /** 조회 기준 날짜. 없으면(미준비) RANKING_NOT_READY. (게시판 조회용) */
    private String latestDate() {
        String date = latestDateOrNull();
        if (date == null) {
            throw new CustomException(ErrorCode.RANKING_NOT_READY);
        }
        return date;
    }

    /** 조회 기준 날짜 또는 null(미준비). 내 순위처럼 미준비를 오류가 아닌 빈 값으로 다루는 경로용. */
    private String latestDateOrNull() {
        return redis.opsForValue().get(RankingRedisWriter.LATEST_KEY);
    }

    private long zcard(String zkey) {
        Long n = redis.opsForZSet().zCard(zkey);
        return n == null ? 0L : n;
    }

    private String zsetKey(String date, RankingType type) {
        return "ranking:" + date + ":" + (type == RankingType.PROFIT ? "profit" : "return_rate");
    }

    private String rowsKey(String date) {
        return "ranking:" + date + ":rows";
    }
}
