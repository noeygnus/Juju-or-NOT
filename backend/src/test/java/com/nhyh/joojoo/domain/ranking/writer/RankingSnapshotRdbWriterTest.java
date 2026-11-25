package com.nhyh.joojoo.domain.ranking.writer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.ranking.entity.RankingSnapshot;
import com.nhyh.joojoo.domain.ranking.repository.RankingSnapshotRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RankingSnapshotRdbWriterTest {

    private static final LocalDate DATE = LocalDate.of(2026, 9, 25);

    @Mock
    private RankingSnapshotRepository rankingSnapshotRepository;

    @InjectMocks
    private RankingSnapshotRdbWriter writer;

    @Captor
    private ArgumentCaptor<Collection<RankingSnapshot>> createdCaptor;

    @Test
    @DisplayName("기존 행은 날짜 기준 1회 조회로 찾아 갱신하고, 없는 유저만 새로 저장한다(유저별 조회 없음)")
    void writeAll_updatesExisting_andSavesOnlyNew() {
        RankingSnapshot existing = RankingSnapshot.of(DATE, 1L, 100L, new BigDecimal("1.0000"), 2, 2);
        given(rankingSnapshotRepository.findByRankingDate(DATE)).willReturn(List.of(existing));

        writer.writeAll(DATE, List.of(
                new RankingEntry(1L, 500L, new BigDecimal("5.0000"), 1, 1),
                new RankingEntry(2L, 300L, new BigDecimal("3.0000"), 2, 2)));

        // 유저 1: 영속 행을 최신 값·순위로 갱신(변경 감지)
        assertThat(existing.getProfit()).isEqualTo(500L);
        assertThat(existing.getReturnRate()).isEqualByComparingTo("5.0000");
        assertThat(existing.getProfitRank()).isEqualTo(1);
        // 유저 2: 신규 저장 대상
        then(rankingSnapshotRepository).should().saveAll(createdCaptor.capture());
        assertThat(createdCaptor.getValue()).extracting(RankingSnapshot::getUserId).containsExactly(2L);
        then(rankingSnapshotRepository).should(never()).findByRankingDateAndUserId(any(), anyLong());
    }

    @Test
    @DisplayName("신규 스냅샷은 isNew=true 라 save 가 merge(SELECT) 없이 persist 된다")
    void newSnapshot_isNew() {
        RankingSnapshot created = RankingSnapshot.of(DATE, 2L, 300L, BigDecimal.ONE, 1, 1);

        assertThat(created.isNew()).isTrue();
        assertThat(created.getId().getRankingDate()).isEqualTo(DATE);
        assertThat(created.getId().getUserId()).isEqualTo(2L);
    }
}
