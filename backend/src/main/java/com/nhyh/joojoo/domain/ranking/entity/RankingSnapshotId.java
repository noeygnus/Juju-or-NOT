package com.nhyh.joojoo.domain.ranking.entity;

import java.io.Serializable;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** RankingSnapshot 복합 키 (ranking_date + user_id). */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class RankingSnapshotId implements Serializable {

    private LocalDate rankingDate;

    private Long userId;
}
