package com.nhyh.joojoo.domain.ranking.entity;

import java.io.Serializable;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** PortfolioDailySnapshot 복합 키 (snapshot_date + user_id). */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class PortfolioDailySnapshotId implements Serializable {

    private LocalDate snapshotDate;

    private Long userId;
}
