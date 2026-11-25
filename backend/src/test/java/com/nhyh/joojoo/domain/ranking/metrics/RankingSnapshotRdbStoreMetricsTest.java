package com.nhyh.joojoo.domain.ranking.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import com.nhyh.joojoo.domain.ranking.repository.RankingRowProjection;
import com.nhyh.joojoo.domain.ranking.repository.RankingSnapshotRepository;
import com.nhyh.joojoo.domain.ranking.store.RankingSnapshotRdbStore;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

/**
 * 랭킹 읽기 스토어 응답시간 계측 검증.
 *
 * <p>조회 정확성(정렬·페이징·순위)은 상위 서비스 테스트가 증명하고, 여기서는 <b>읽기 3경로가 각각
 * {@code ranking.store.duration} 타이머를 {@code backend=rdb}·{@code op}별로 정확히 1회 기록하는지</b>만
 * 검증한다. 실제 {@link RankingMetrics}에 {@link SimpleMeterRegistry}를 물려 값 변화를 직접 읽는다.
 * (Redis 전환 후에는 같은 이름에 {@code backend=redis} 로 A/B 비교된다.)
 */
@ExtendWith(MockitoExtension.class)
class RankingSnapshotRdbStoreMetricsTest {

    private static final LocalDate DATE = LocalDate.of(2026, 9, 19);
    private static final long USER_ID = 7L;

    @Mock
    private RankingSnapshotRepository rankingSnapshotRepository;
    @Mock
    private UserRepository userRepository;

    private MeterRegistry registry;
    private RankingSnapshotRdbStore store;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        RankingMetrics rankingMetrics = new RankingMetrics(registry);
        store = new RankingSnapshotRdbStore(rankingSnapshotRepository, userRepository, rankingMetrics);
    }

    private double timerCount(String op) {
        return registry.get("ranking.store.duration")
                .tags("backend", "rdb", "op", op)
                .timer().count();
    }

    @Test
    @DisplayName("게시판 조회는 op=board 로 1회 기록된다")
    void board_계측() {
        given(rankingSnapshotRepository.findLatestRankingDate()).willReturn(Optional.of(DATE));
        Page<RankingRowProjection> emptyPage = new PageImpl<>(List.of());
        given(rankingSnapshotRepository.findReturnRateRanking(
                any(LocalDate.class), anyString(), any(Pageable.class))).willReturn(emptyPage);

        store.getRankings(RankingType.RETURN_RATE, null, 0, 20);

        assertThat(timerCount("board")).isEqualTo(1.0);
    }

    @Test
    @DisplayName("내 순위 조회는 op=my_ranking 으로 1회 기록된다 (스냅샷 없어도 기록)")
    void myRanking_계측() {
        given(rankingSnapshotRepository.findLatestRankingDate()).willReturn(Optional.of(DATE));
        given(rankingSnapshotRepository.findByRankingDateAndUserId(DATE, USER_ID)).willReturn(Optional.empty());

        store.getMyRanking(RankingType.RETURN_RATE, USER_ID);

        assertThat(timerCount("my_ranking")).isEqualTo(1.0);
    }

    @Test
    @DisplayName("내 순위 변동 조회는 op=my_history 로 1회 기록된다")
    void myHistory_계측() {
        LocalDate from = DATE.minusDays(6);
        given(rankingSnapshotRepository
                .findByUserIdAndRankingDateBetweenOrderByRankingDateAsc(USER_ID, from, DATE))
                .willReturn(List.of());

        store.getMyRankHistory(RankingType.RETURN_RATE, USER_ID, from, DATE);

        assertThat(timerCount("my_history")).isEqualTo(1.0);
    }
}
