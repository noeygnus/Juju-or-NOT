package com.nhyh.joojoo.domain.ranking.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import com.nhyh.joojoo.domain.ranking.metrics.RankingMetrics;
import com.nhyh.joojoo.domain.ranking.store.RankingStore.RankHistoryPoint;
import com.nhyh.joojoo.domain.ranking.store.RankingStore.RankingPage;
import com.nhyh.joojoo.domain.ranking.store.RankingStore.RankingRow;
import com.nhyh.joojoo.domain.ranking.writer.RankingRedisWriter;
import com.nhyh.joojoo.global.exception.CustomException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.DefaultTypedTuple;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 랭킹 Redis 조회 검증. 실제 Redis 없이 {@link StringRedisTemplate} 연산을 mock 으로 물려,
 * ZSET(순위)+HASH(표시데이터) 조립·검색/히스토리의 RDB 위임·미준비 처리를 본다.
 *
 * <p>RDB 결과와의 완전 동치(같은 스냅샷 → 동일 순위·값)는 실 Redis+DB 통합이 필요해 여기서 다루지 않고,
 * 적재(RankingRedisWriter)·조회(이 클래스)가 같은 키/직렬화 규약을 쓰는 것으로 보장한다.
 */
@ExtendWith(MockitoExtension.class)
class RankingRedisStoreTest {

    private static final String DATE = "2026-09-22";
    private static final String RR_KEY = "ranking:2026-09-22:return_rate";
    private static final String ROWS_KEY = "ranking:2026-09-22:rows";

    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ZSetOperations<String, String> zset;
    @Mock
    private HashOperations<String, Object, Object> hash;
    @Mock
    private ValueOperations<String, String> value;
    @Mock
    private RankingSnapshotRdbStore rdbStore;

    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private RankingRedisStore store;

    private RankingRedisStore store() {
        if (store == null) {
            store = new RankingRedisStore(redis, objectMapper, rdbStore,
                    new RankingMetrics(new SimpleMeterRegistry()));
        }
        return store;
    }

    private String rowJson(long profit, String returnRate, long characterId, String nickname) {
        return objectMapper.writeValueAsString(
                new RankingRedisWriter.RowValue(profit, new BigDecimal(returnRate), characterId, nickname));
    }

    @Test
    @DisplayName("게시판: ZRANGE(순위 오름차순)로 멤버를 뽑고 HASH 로 표시데이터를 합쳐 페이지를 만든다")
    void board_zset_hash_조립() {
        given(redis.opsForValue()).willReturn(value);
        given(value.get(RankingRedisWriter.LATEST_KEY)).willReturn(DATE);
        given(redis.opsForZSet()).willReturn(zset);
        given(zset.zCard(RR_KEY)).willReturn(2L);
        Set<TypedTuple<String>> tuples = new LinkedHashSet<>(List.of(
                new DefaultTypedTuple<>("3", 1.0),
                new DefaultTypedTuple<>("7", 2.0)));
        given(zset.rangeWithScores(RR_KEY, 0, 19)).willReturn(tuples);
        given(redis.opsForHash()).willReturn(hash);
        given(hash.multiGet(eq(ROWS_KEY), anyList())).willReturn(List.of(
                rowJson(300, "30.0000", 33, "삼"),
                rowJson(700, "70.0000", 77, "칠")));

        RankingPage page = store().getRankings(RankingType.RETURN_RATE, null, 0, 20);

        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.page()).isZero();
        assertThat(page.rows()).extracting(RankingRow::rank).containsExactly(1, 2);
        assertThat(page.rows()).extracting(RankingRow::nickname).containsExactly("삼", "칠");
        assertThat(page.rows().get(0).characterId()).isEqualTo(33L);
        assertThat(page.rows().get(0).profit()).isEqualTo(300L);
        assertThat(page.rows().get(1).returnRate()).isEqualByComparingTo("70.0000");
    }

    @Test
    @DisplayName("내 순위: ZSCORE 로 순위, HASH 로 표시데이터를 읽는다")
    void myRanking_score_row() {
        given(redis.opsForValue()).willReturn(value);
        given(value.get(RankingRedisWriter.LATEST_KEY)).willReturn(DATE);
        given(redis.opsForZSet()).willReturn(zset);
        given(zset.score(RR_KEY, "7")).willReturn(2.0);
        given(redis.opsForHash()).willReturn(hash);
        given(hash.get(ROWS_KEY, "7")).willReturn(rowJson(700, "70.0000", 77, "칠"));

        Optional<RankingRow> row = store().getMyRanking(RankingType.RETURN_RATE, 7L);

        assertThat(row).isPresent();
        assertThat(row.get().rank()).isEqualTo(2);
        assertThat(row.get().nickname()).isEqualTo("칠");
        assertThat(row.get().characterId()).isEqualTo(77L);
    }

    @Test
    @DisplayName("내 순위: 랭킹에 없으면(ZSCORE null) 빈 값")
    void myRanking_없으면_empty() {
        given(redis.opsForValue()).willReturn(value);
        given(value.get(RankingRedisWriter.LATEST_KEY)).willReturn(DATE);
        given(redis.opsForZSet()).willReturn(zset);
        given(zset.score(RR_KEY, "9")).willReturn(null);

        assertThat(store().getMyRanking(RankingType.RETURN_RATE, 9L)).isEmpty();
    }

    @Test
    @DisplayName("닉네임 검색은 Redis 를 쓰지 않고 RDB 로 위임한다")
    void 검색_RDB_위임() {
        RankingPage rdbPage = new RankingPage(List.of(), 0, 20, 0, 0);
        given(rdbStore.getRankings(RankingType.RETURN_RATE, "철", 0, 20)).willReturn(rdbPage);

        RankingPage result = store().getRankings(RankingType.RETURN_RATE, "철", 0, 20);

        assertThat(result).isSameAs(rdbPage);
        verifyNoInteractions(redis);
    }

    @Test
    @DisplayName("순위 변동 이력은 Redis 를 쓰지 않고 RDB 로 위임한다")
    void 히스토리_RDB_위임() {
        LocalDate from = LocalDate.of(2026, 9, 16);
        LocalDate to = LocalDate.of(2026, 9, 22);
        List<RankHistoryPoint> points = List.of(new RankHistoryPoint(to, 1));
        given(rdbStore.getMyRankHistory(RankingType.RETURN_RATE, 7L, from, to)).willReturn(points);

        List<RankHistoryPoint> result = store().getMyRankHistory(RankingType.RETURN_RATE, 7L, from, to);

        assertThat(result).isSameAs(points);
        verifyNoInteractions(redis);
    }

    @Test
    @DisplayName("게시판: 스냅샷 미준비(latest 없음)면 RANKING_NOT_READY")
    void board_미준비_예외() {
        given(redis.opsForValue()).willReturn(value);
        given(value.get(RankingRedisWriter.LATEST_KEY)).willReturn(null);

        assertThatThrownBy(() -> store().getRankings(RankingType.RETURN_RATE, null, 0, 20))
                .isInstanceOf(CustomException.class);
    }

    @Test
    @DisplayName("hasData 는 latest 키 존재 여부다")
    void hasData_latest키() {
        given(redis.hasKey(RankingRedisWriter.LATEST_KEY)).willReturn(true);
        assertThat(store().hasData()).isTrue();
    }
}
