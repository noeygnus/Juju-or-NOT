package com.nhyh.joojoo.domain.ranking.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

/**
 * 랭킹 조회 API 가 읽는 읽기 모델. (ranking_date, user_id) 복합 키.
 *
 * <p>스케줄러가 전 유저의 누적 손익금/누적 수익률을 계산하고 순위를 미리 매겨 "오늘" 행을 upsert 한다.
 * 조회 API 는 이 스냅샷만 정렬·페이징해 응답하므로, 요청 때마다 성과를 재계산하지 않는다.
 * 향후 Redis Sorted Set 으로 옮길 때도 이 엔티티의 값·순위 구조가 그대로 대응된다.
 */
@Entity
@Table(name = "ranking_snapshots")
@IdClass(RankingSnapshotId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RankingSnapshot extends BaseEntity implements Persistable<RankingSnapshotId> {

    @Id
    @Column(name = "ranking_date")
    private LocalDate rankingDate;

    @Id
    @Column(name = "user_id")
    private Long userId;

    /** 누적 주식 손익금(원) = Σ 일별 손익 = 총자산 - 총 코인 유입액. */
    @Column(name = "profit", nullable = false)
    private Long profit;

    /** 누적 투자 수익률(%) = Π(1 + 일별수익률) - 1 (Time-Weighted Return). */
    @Column(name = "return_rate", nullable = false)
    private BigDecimal returnRate;

    /** 손익금 내림차순 순위(1 = 최고). */
    @Column(name = "profit_rank", nullable = false)
    private Integer profitRank;

    /** 수익률 내림차순 순위(1 = 최고). */
    @Column(name = "return_rate_rank", nullable = false)
    private Integer returnRateRank;

    @Builder
    private RankingSnapshot(LocalDate rankingDate, Long userId, Long profit, BigDecimal returnRate,
                           Integer profitRank, Integer returnRateRank) {
        this.rankingDate = rankingDate;
        this.userId = userId;
        this.profit = profit;
        this.returnRate = returnRate;
        this.profitRank = profitRank;
        this.returnRateRank = returnRateRank;
    }

    /** 특정 날짜·유저의 랭킹 스냅샷을 생성한다. */
    public static RankingSnapshot of(LocalDate rankingDate, Long userId, long profit,
                                     BigDecimal returnRate, int profitRank, int returnRateRank) {
        return RankingSnapshot.builder()
                .rankingDate(rankingDate).userId(userId)
                .profit(profit).returnRate(returnRate)
                .profitRank(profitRank).returnRateRank(returnRateRank)
                .build();
    }

    /** 진행 중인 "오늘" 랭킹을 최신 값·순위로 다시 반영한다(15분 주기 재계산). */
    public void update(long profit, BigDecimal returnRate, int profitRank, int returnRateRank) {
        this.profit = profit;
        this.returnRate = returnRate;
        this.profitRank = profitRank;
        this.returnRateRank = returnRateRank;
    }

    // --- Persistable ---
    // 복합 키를 직접 지정하는 엔티티라 save() 의 기본 판정(id 값 있음 → 기존 엔티티)이 merge(SELECT 후 INSERT)를 탄다.
    // 스냅샷 갱신은 기존 행을 미리 일괄 조회해 갱신/신규를 이미 가르므로, 신규 행마다 나가던 SELECT 를 없애려고
    // createdAt(@CreatedDate, 최초 persist 시 채워짐)으로 신규 여부를 판정해 곧바로 persist(INSERT)하게 한다.
    @Override
    public RankingSnapshotId getId() {
        return new RankingSnapshotId(rankingDate, userId);
    }

    @Override
    public boolean isNew() {
        return getCreatedAt() == null;
    }
}
