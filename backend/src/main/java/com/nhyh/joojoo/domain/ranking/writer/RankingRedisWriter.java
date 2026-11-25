package com.nhyh.joojoo.domain.ranking.writer;

import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * 계산이 끝난 랭킹을 Redis(Sorted Set + Hash)에 적재하는 구현. RDB 저장의 <b>읽기 전용 투영</b>이다.
 *
 * <p>키 구조(하루 1세트, {@code date} = 스냅샷 날짜):
 * <ul>
 *   <li>{@code ranking:{date}:return_rate} (ZSET) — member=userId, <b>score=returnRateRank</b></li>
 *   <li>{@code ranking:{date}:profit}      (ZSET) — member=userId, score=profitRank</li>
 *   <li>{@code ranking:{date}:rows}        (HASH) — userId → JSON{profit,returnRate,characterId,nickname}</li>
 *   <li>{@code ranking:latest}             (STRING) — 최신 스냅샷 날짜</li>
 * </ul>
 *
 * <p>score 를 원본 값이 아니라 <b>배치가 이미 매긴 순위(1..N, 유일)</b>로 저장한다. 덕분에 동점 처리·정렬
 * 방향을 Redis 에서 다시 다룰 필요가 없고, RDB 스냅샷과 순서가 정확히 일치한다.
 *
 * <p>표시데이터(nickname/characterId)는 조회 시 DB 를 타지 않도록 적재 시 denormalize 한다(신선도 ≤ 재적재 주기).
 * RDB 조회가 ACTIVE 유저만 노출하는 것과 맞추기 위해 <b>ACTIVE 유저만</b> 적재한다(중도 탈퇴 반영은 다음 재적재까지 지연).
 *
 * <p><b>원자적 교체</b>: 이번 회차 전체를 이 호출만의 임시 키(UUID 접미사)에 먼저 쓰고, 다 쓴 뒤 MULTI/EXEC 안에서
 * RENAME 으로 실제 키와 한 번에 바꾼다. Redis 명령은 실행 즉시 다른 클라이언트에 보이므로, 실제 키에 유저별로
 * 덮어쓰면 적재 도중 옛 순위와 새 순위가 섞여 같은 순위가 두 명 보인다(1만 명 기준 적재 약 6초 내내 관찰됨).
 * 매번 키를 통째로 새로 만들므로 이번 회차에서 빠진 멤버(탈퇴·비활성)도 자연히 사라진다. 임시 키가 호출마다
 * 달라 기동 시 워밍업과 15분 재적재가 동시에 돌아도 서로의 적재를 건드리지 않는다(마지막 교체가 이긴다).
 *
 * <p><b>대량 명령</b>: 멤버마다 ZADD/HSET 을 보내면 1만 명 = 3만 번 왕복이라, {@link #CHUNK_SIZE}명씩 여러 멤버를
 * 담은 ZADD/HSET 한 번으로 보낸다.
 */
@Component
@RequiredArgsConstructor
public class RankingRedisWriter implements RankingSnapshotWriter {

    /** 최신 스냅샷 날짜 포인터 키. 조회는 이 날짜의 키들을 읽는다. */
    public static final String LATEST_KEY = "ranking:latest";

    /** 조회는 항상 최신 날짜만 보므로 과거 키는 오래 둘 필요 없다. 재적재 주기(15분)보다 충분히 큰 값. */
    private static final Duration TTL = Duration.ofDays(2);

    /** ZADD/HSET 한 번에 담는 멤버 수. 명령 하나가 과하게 커지지 않도록 나눈다. */
    static final int CHUNK_SIZE = 1_000;

    private final StringRedisTemplate redis;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    @Override
    public void writeAll(LocalDate rankingDate, List<RankingEntry> entries) {
        // 계산 결과가 아예 없으면(거래 유저 없음 등) 기존 적재분을 건드리지 않는다(RDB writer 와 동일하게 no-op).
        if (entries.isEmpty()) {
            return;
        }

        Map<Long, User> users = loadUsers(entries);
        String date = rankingDate.toString();
        String returnRateKey = key(date, "return_rate");
        String profitKey = key(date, "profit");
        String rowsKey = key(date, "rows");

        // 1) 이번 회차 데이터 조립 (ACTIVE 유저만)
        List<TypedTuple<String>> returnRateTuples = new ArrayList<>();
        List<TypedTuple<String>> profitTuples = new ArrayList<>();
        Map<String, String> rowValues = new HashMap<>();
        for (RankingEntry entry : entries) {
            User user = users.get(entry.userId());
            if (user == null || user.getStatus() != UserStatus.ACTIVE) {
                continue;
            }
            String member = String.valueOf(entry.userId());
            returnRateTuples.add(TypedTuple.of(member, (double) entry.returnRateRank()));
            profitTuples.add(TypedTuple.of(member, (double) entry.profitRank()));
            rowValues.put(member, serializeRow(entry, user));
        }

        // 2) 임시 키에 대량 명령으로 적재 (조회는 아직 이전 회차 키를 본다)
        String tmpSuffix = ":tmp:" + UUID.randomUUID();
        String returnRateTmp = returnRateKey + tmpSuffix;
        String profitTmp = profitKey + tmpSuffix;
        String rowsTmp = rowsKey + tmpSuffix;
        boolean empty = rowValues.isEmpty();
        if (!empty) {
            addInChunks(returnRateTmp, returnRateTuples);
            addInChunks(profitTmp, profitTuples);
            putAllInChunks(rowsTmp, rowValues);
            // RENAME 은 원본 키의 TTL 을 그대로 옮기므로 교체 전에 임시 키에 TTL 을 건다.
            redis.expire(returnRateTmp, TTL);
            redis.expire(profitTmp, TTL);
            redis.expire(rowsTmp, TTL);
        }

        // 3) 실제 키로 원자적 교체 + 최신 날짜 포인터 갱신 (MULTI/EXEC: 다른 클라이언트는 중간 상태를 보지 못한다)
        redis.execute(new SessionCallback<List<Object>>() {
            @Override
            @SuppressWarnings({"unchecked", "rawtypes"})
            public List<Object> execute(RedisOperations operations) throws DataAccessException {
                RedisOperations<String, String> ops = operations;
                ops.multi();
                if (empty) {
                    // 적재 대상(ACTIVE)이 하나도 없으면 이전 회차 멤버도 모두 빠진 것이므로 키를 비운다.
                    ops.delete(List.of(returnRateKey, profitKey, rowsKey));
                } else {
                    ops.rename(returnRateTmp, returnRateKey);
                    ops.rename(profitTmp, profitKey);
                    ops.rename(rowsTmp, rowsKey);
                }
                ops.opsForValue().set(LATEST_KEY, date);
                return ops.exec();
            }
        });
    }

    private void addInChunks(String key, List<TypedTuple<String>> tuples) {
        for (int from = 0; from < tuples.size(); from += CHUNK_SIZE) {
            List<TypedTuple<String>> chunk = tuples.subList(from, Math.min(from + CHUNK_SIZE, tuples.size()));
            redis.opsForZSet().add(key, new LinkedHashSet<>(chunk));
        }
    }

    private void putAllInChunks(String key, Map<String, String> values) {
        List<Map.Entry<String, String>> all = new ArrayList<>(values.entrySet());
        for (int from = 0; from < all.size(); from += CHUNK_SIZE) {
            Map<String, String> chunk = new HashMap<>();
            for (Map.Entry<String, String> e : all.subList(from, Math.min(from + CHUNK_SIZE, all.size()))) {
                chunk.put(e.getKey(), e.getValue());
            }
            redis.opsForHash().putAll(key, chunk);
        }
    }

    private Map<Long, User> loadUsers(List<RankingEntry> entries) {
        List<Long> ids = entries.stream().map(RankingEntry::userId).toList();
        return userRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private String serializeRow(RankingEntry entry, User user) {
        try {
            return objectMapper.writeValueAsString(new RowValue(
                    entry.profit(), entry.returnRate(), user.getCharacterId(), user.getNickname()));
        } catch (JacksonException e) {
            throw new IllegalStateException("랭킹 행 직렬화 실패: userId=" + entry.userId(), e);
        }
    }

    private String key(String date, String suffix) {
        return "ranking:" + date + ":" + suffix;
    }

    /** Redis HASH 에 저장되는 유저별 표시데이터. 조회 측(RankingRedisStore)이 그대로 역직렬화한다. */
    public record RowValue(long profit, BigDecimal returnRate, Long characterId, String nickname) {
    }
}
