package com.nhyh.joojoo.domain.ranking.store;

import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import com.nhyh.joojoo.domain.ranking.entity.RankingSnapshot;
import com.nhyh.joojoo.domain.ranking.metrics.RankingMetrics;
import com.nhyh.joojoo.domain.ranking.repository.RankingRowProjection;
import com.nhyh.joojoo.domain.ranking.repository.RankingSnapshotRepository;
import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

/**
 * ranking_snapshots(+users 조인)에서 랭킹을 읽는 기본 구현.
 * 조회는 항상 가장 최근 스냅샷 날짜 기준이며, 순위는 스냅샷에 미리 매겨진 값을 그대로 사용한다.
 */
@Component
@RequiredArgsConstructor
public class RankingSnapshotRdbStore implements RankingStore {

    /** 이 구현의 저장 방식 태그 값. Redis 구현이 생기면 그쪽은 "redis"로 계측한다. */
    private static final String BACKEND = "rdb";

    private final RankingSnapshotRepository rankingSnapshotRepository;
    private final UserRepository userRepository;
    private final RankingMetrics rankingMetrics;

    @Override
    public boolean hasData() {
        return rankingSnapshotRepository.findLatestRankingDate().isPresent();
    }

    @Override
    public RankingPage getRankings(RankingType type, String nickname, int page, int size) {
        return rankingMetrics.recordRead(BACKEND, "board", () -> {
            LocalDate date = rankingSnapshotRepository.findLatestRankingDate()
                    .orElseThrow(() -> new CustomException(ErrorCode.RANKING_NOT_READY));

            // 검색이 없으면 빈 문자열 → like '%%' 로 전체 매치(널 바인딩 회피).
            // 입력의 LIKE 와일드카드(%, _)와 이스케이프 문자(!)는 리터럴로 취급하도록 이스케이프한다(쿼리의 escape '!' 와 짝).
            String keyword = (nickname == null || nickname.isBlank()) ? "" : escapeLike(nickname.trim());
            Pageable pageable = PageRequest.of(page, size);

            Page<RankingRowProjection> result = type == RankingType.PROFIT
                    ? rankingSnapshotRepository.findProfitRanking(date, keyword, pageable)
                    : rankingSnapshotRepository.findReturnRateRanking(date, keyword, pageable);

            List<RankingRow> rows = result.getContent().stream()
                    .map(r -> new RankingRow(r.getRank(), r.getCharacterId(), r.getNickname(),
                            r.getProfit(), r.getReturnRate()))
                    .toList();

            return new RankingPage(rows, result.getNumber(), result.getSize(),
                    result.getTotalPages(), result.getTotalElements());
        });
    }

    @Override
    public Optional<RankingRow> getMyRanking(RankingType type, Long userId) {
        return rankingMetrics.recordRead(BACKEND, "my_ranking", () -> {
            LocalDate date = rankingSnapshotRepository.findLatestRankingDate().orElse(null);
            if (date == null) {
                return Optional.empty();
            }
            return rankingSnapshotRepository.findByRankingDateAndUserId(date, userId)
                    .flatMap(snapshot -> userRepository.findById(userId)
                            .map(user -> toRow(type, snapshot, user)));
        });
    }

    @Override
    public List<RankHistoryPoint> getMyRankHistory(RankingType type, Long userId,
                                                   LocalDate from, LocalDate to) {
        return rankingMetrics.recordRead(BACKEND, "my_history", () ->
                rankingSnapshotRepository
                        .findByUserIdAndRankingDateBetweenOrderByRankingDateAsc(userId, from, to)
                        .stream()
                        .map(snapshot -> new RankHistoryPoint(snapshot.getRankingDate(), rankOf(type, snapshot)))
                        .toList());
    }

    /** LIKE 특수문자를 이스케이프한다. 이스케이프 문자 '!' 자신을 먼저 처리한 뒤 %, _ 를 리터럴화한다. */
    private String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private RankingRow toRow(RankingType type, RankingSnapshot snapshot, User user) {
        return new RankingRow(rankOf(type, snapshot), user.getCharacterId(), user.getNickname(),
                snapshot.getProfit(), snapshot.getReturnRate());
    }

    /** 선택한 기준에 해당하는 순위를 고른다. */
    private int rankOf(RankingType type, RankingSnapshot snapshot) {
        return type == RankingType.PROFIT
                ? snapshot.getProfitRank()
                : snapshot.getReturnRateRank();
    }
}
