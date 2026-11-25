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
 * 유저별 하루치 투자 성과 스냅샷. (snapshot_date, user_id) 복합 키.
 *
 * <p>스케줄러가 "오늘" 행을 15분 주기로 재계산해 upsert 하므로 하루 동안은 변경된다(→ BaseEntity 로 updatedAt 관리).
 * 지난 날짜의 행은 다시 갱신되지 않고 확정된 이력으로 남아, 직전 기준자산 산정·일별 성과 이력의 원천이 된다.
 */
@Entity
@Table(name = "portfolio_daily_snapshots")
@IdClass(PortfolioDailySnapshotId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PortfolioDailySnapshot extends BaseEntity implements Persistable<PortfolioDailySnapshotId> {

    @Id
    @Column(name = "snapshot_date")
    private LocalDate snapshotDate;

    @Id
    @Column(name = "user_id")
    private Long userId;

    /** 스냅샷 시점 총자산 = 현금 잔액 + Σ(보유수량 × 현재가). */
    @Column(name = "total_asset", nullable = false)
    private Long totalAsset;

    /** 당일 순수 주식 손익 = 총자산 - 전일 총자산 - 당일 코인 유입액. */
    @Column(name = "daily_pnl", nullable = false)
    private Long dailyPnl;

    /** 당일 주식 수익률(%) = daily_pnl / 전일 총자산 × 100. 전일 총자산이 0이면 0. */
    @Column(name = "daily_return_rate", nullable = false)
    private BigDecimal dailyReturnRate;

    @Builder
    private PortfolioDailySnapshot(LocalDate snapshotDate, Long userId, Long totalAsset,
                                  Long dailyPnl, BigDecimal dailyReturnRate) {
        this.snapshotDate = snapshotDate;
        this.userId = userId;
        this.totalAsset = totalAsset;
        this.dailyPnl = dailyPnl;
        this.dailyReturnRate = dailyReturnRate;
    }

    /** 특정 날짜·유저의 성과 스냅샷을 생성한다. */
    public static PortfolioDailySnapshot of(LocalDate snapshotDate, Long userId, long totalAsset,
                                            long dailyPnl, BigDecimal dailyReturnRate) {
        return PortfolioDailySnapshot.builder()
                .snapshotDate(snapshotDate).userId(userId)
                .totalAsset(totalAsset).dailyPnl(dailyPnl).dailyReturnRate(dailyReturnRate)
                .build();
    }

    /** 진행 중인 "오늘" 스냅샷을 최신 계산값으로 다시 반영한다(하루 안 여러 번 호출됨). */
    public void update(long totalAsset, long dailyPnl, BigDecimal dailyReturnRate) {
        this.totalAsset = totalAsset;
        this.dailyPnl = dailyPnl;
        this.dailyReturnRate = dailyReturnRate;
    }

    // --- Persistable ---
    // 복합 키를 직접 지정하는 엔티티라 save() 의 기본 판정(id 값 있음 → 기존 엔티티)이 merge(SELECT 후 INSERT)를 탄다.
    // 스냅샷 갱신은 기존 행을 미리 일괄 조회해 갱신/신규를 이미 가르므로, 신규 행마다 나가던 SELECT 를 없애려고
    // createdAt(@CreatedDate, 최초 persist 시 채워짐)으로 신규 여부를 판정해 곧바로 persist(INSERT)하게 한다.
    @Override
    public PortfolioDailySnapshotId getId() {
        return new PortfolioDailySnapshotId(snapshotDate, userId);
    }

    @Override
    public boolean isNew() {
        return getCreatedAt() == null;
    }
}
