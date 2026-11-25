package com.nhyh.joojoo.domain.ranking.writer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 랭킹 Redis 적재 검증. 실제 Redis 없이 {@link StringRedisTemplate} 연산을 mock 으로 물려,
 * writeAll 이 <b>임시 키에 대량 명령(ZADD/HSET 여러 멤버)으로 쓰고, MULTI/EXEC 안에서 실제 키로 RENAME 교체 +
 * latest 갱신</b>하는지 본다. MULTI/EXEC 블록은 {@link SessionCallback}을 캡처해 mock {@link RedisOperations}로 실행한다.
 * ({@link ObjectMapper}는 실제 인스턴스를 써서 직렬화 결과까지 대조한다.)
 */
@ExtendWith(MockitoExtension.class)
class RankingRedisWriterTest {

    private static final LocalDate DATE = LocalDate.of(2026, 9, 22);
    private static final String RR_KEY = "ranking:2026-09-22:return_rate";
    private static final String PROFIT_KEY = "ranking:2026-09-22:profit";
    private static final String ROWS_KEY = "ranking:2026-09-22:rows";
    private static final Duration TTL = Duration.ofDays(2);

    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ZSetOperations<String, String> zset;
    @Mock
    private HashOperations<String, Object, Object> hash;
    @Mock
    private RedisOperations<String, String> txOps;
    @Mock
    private ValueOperations<String, String> txValue;
    @Mock
    private UserRepository userRepository;

    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private RankingRedisWriter writer;

    @BeforeEach
    void setUp() {
        writer = new RankingRedisWriter(redis, userRepository, objectMapper);
    }

    private void wireBulkOps() {
        given(redis.opsForZSet()).willReturn(zset);
        given(redis.opsForHash()).willReturn(hash);
    }

    /** writeAll 이 넘긴 MULTI/EXEC 블록을 mock 트랜잭션 연산으로 실행한다. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void runCapturedTransaction() {
        ArgumentCaptor<SessionCallback> captor = ArgumentCaptor.forClass(SessionCallback.class);
        verify(redis).execute(captor.capture());
        given(txOps.opsForValue()).willReturn(txValue);
        captor.getValue().execute(txOps);
    }

    private User user(long id, String nickname, long characterId, UserStatus status) {
        User u = User.createPending();
        ReflectionTestUtils.setField(u, "id", id);
        ReflectionTestUtils.setField(u, "nickname", nickname);
        ReflectionTestUtils.setField(u, "characterId", characterId);
        ReflectionTestUtils.setField(u, "status", status);
        return u;
    }

    private RankingEntry entry(long userId, long profit, String returnRate, int profitRank, int returnRateRank) {
        return new RankingEntry(userId, profit, new BigDecimal(returnRate), profitRank, returnRateRank);
    }

    private String rowJson(long profit, String returnRate, long characterId, String nickname) throws Exception {
        return objectMapper.writeValueAsString(
                new RankingRedisWriter.RowValue(profit, new BigDecimal(returnRate), characterId, nickname));
    }

    /** ZADD 로 보낸 튜플을 member → score 로 모은다. */
    @SuppressWarnings("unchecked")
    private Map<String, Double> capturedScores(String keyPrefix) {
        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Set<TypedTuple<String>>> tuples = ArgumentCaptor.forClass(Set.class);
        verify(zset, org.mockito.Mockito.atLeastOnce()).add(keys.capture(), tuples.capture());
        List<TypedTuple<String>> all = new ArrayList<>();
        for (int i = 0; i < keys.getAllValues().size(); i++) {
            if (keys.getAllValues().get(i).startsWith(keyPrefix + ":tmp:")) {
                all.addAll(tuples.getAllValues().get(i));
            }
        }
        return all.stream().collect(Collectors.toMap(TypedTuple::getValue, TypedTuple::getScore));
    }

    @Test
    @DisplayName("적재: 임시 키에 순위(ZSET)·표시데이터(HASH)를 대량 명령으로 쓰고, MULTI/EXEC 안에서 실제 키로 교체한다")
    void 적재_임시키_후_원자적교체() throws Exception {
        wireBulkOps();
        given(userRepository.findAllById(anyList()))
                .willReturn(List.of(user(7, "철수", 2, UserStatus.ACTIVE), user(3, "영희", 5, UserStatus.ACTIVE)));

        writer.writeAll(DATE, List.of(
                entry(7, 1000, "15.0000", 1, 2),
                entry(3, 500, "20.0000", 2, 1)));

        // ZSET: score = 배치가 매긴 순위. 실제 키가 아니라 임시 키에 쓴다.
        assertThat(capturedScores(RR_KEY)).containsExactlyInAnyOrderEntriesOf(Map.of("7", 2.0, "3", 1.0));
        assertThat(capturedScores(PROFIT_KEY)).containsExactlyInAnyOrderEntriesOf(Map.of("7", 1.0, "3", 2.0));
        verify(zset, never()).add(eq(RR_KEY), anySet());
        verify(zset, never()).add(eq(PROFIT_KEY), anySet());

        // HASH: 표시데이터(닉네임·캐릭터) denormalize, 임시 키에 한 번에
        ArgumentCaptor<String> rowsKey = ArgumentCaptor.forClass(String.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<Object, Object>> rows = ArgumentCaptor.forClass(Map.class);
        verify(hash).putAll(rowsKey.capture(), rows.capture());
        assertThat(rowsKey.getValue()).startsWith(ROWS_KEY + ":tmp:");
        assertThat(rows.getValue()).containsExactlyInAnyOrderEntriesOf(Map.of(
                "7", rowJson(1000, "15.0000", 2, "철수"),
                "3", rowJson(500, "20.0000", 5, "영희")));
        String tmpSuffix = rowsKey.getValue().substring(ROWS_KEY.length());

        // 교체 전에 임시 키에 TTL (RENAME 이 TTL 을 옮긴다)
        verify(redis).expire(RR_KEY + tmpSuffix, TTL);
        verify(redis).expire(PROFIT_KEY + tmpSuffix, TTL);
        verify(redis).expire(ROWS_KEY + tmpSuffix, TTL);

        // MULTI → RENAME ×3 → latest → EXEC
        runCapturedTransaction();
        InOrder tx = inOrder(txOps, txValue);
        tx.verify(txOps).multi();
        tx.verify(txOps).rename(RR_KEY + tmpSuffix, RR_KEY);
        tx.verify(txOps).rename(PROFIT_KEY + tmpSuffix, PROFIT_KEY);
        tx.verify(txOps).rename(ROWS_KEY + tmpSuffix, ROWS_KEY);
        tx.verify(txValue).set(RankingRedisWriter.LATEST_KEY, "2026-09-22");
        tx.verify(txOps).exec();
    }

    @Test
    @DisplayName("비활성 유저는 적재하지 않는다(RDB 조회의 ACTIVE 필터와 정합) — 교체 방식이라 이전 회차에서도 자연히 빠진다")
    void 비활성유저_스킵() {
        wireBulkOps();
        given(userRepository.findAllById(anyList()))
                .willReturn(List.of(user(7, "철수", 2, UserStatus.ACTIVE), user(3, "영희", 5, UserStatus.WITHDRAWN)));

        writer.writeAll(DATE, List.of(
                entry(7, 1000, "15.0000", 1, 2),
                entry(3, 500, "20.0000", 2, 1)));

        assertThat(capturedScores(RR_KEY)).containsOnlyKeys("7");
        assertThat(capturedScores(PROFIT_KEY)).containsOnlyKeys("7");
    }

    @Test
    @DisplayName("대량 명령은 CHUNK_SIZE 명씩 나눠 보낸다(멤버마다 보내지 않는다)")
    void 청크_분할() {
        wireBulkOps();
        int n = RankingRedisWriter.CHUNK_SIZE * 2 + 500;   // 2,500명 → 키마다 3번
        List<User> users = new ArrayList<>();
        List<RankingEntry> entries = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            users.add(user(i, "u" + i, 1, UserStatus.ACTIVE));
            entries.add(entry(i, i, "1.0000", i, i));
        }
        given(userRepository.findAllById(anyList())).willReturn(users);

        writer.writeAll(DATE, entries);

        verify(zset, times(6)).add(anyString(), anySet());   // return_rate 3 + profit 3
        verify(hash, times(3)).putAll(anyString(), anyMap());
        assertThat(capturedScores(RR_KEY)).hasSize(n);
    }

    @Test
    @DisplayName("적재 대상(ACTIVE)이 하나도 없으면 실제 키를 비우고 latest 만 갱신한다")
    void 전원비활성_키비움() {
        given(userRepository.findAllById(anyList()))
                .willReturn(List.of(user(3, "영희", 5, UserStatus.WITHDRAWN)));

        writer.writeAll(DATE, List.of(entry(3, 500, "20.0000", 1, 1)));

        verify(redis, never()).opsForZSet();
        verify(redis, never()).expire(anyString(), any(Duration.class));
        runCapturedTransaction();
        verify(txOps).delete(List.of(RR_KEY, PROFIT_KEY, ROWS_KEY));
        verify(txOps, never()).rename(anyString(), anyString());
        verify(txValue).set(RankingRedisWriter.LATEST_KEY, "2026-09-22");
    }

    @Test
    @DisplayName("계산 결과가 없으면 기존 적재분을 건드리지 않는다(no-op)")
    void 빈entries_noop() {
        writer.writeAll(DATE, List.of());

        verifyNoInteractions(redis, userRepository);
    }
}
