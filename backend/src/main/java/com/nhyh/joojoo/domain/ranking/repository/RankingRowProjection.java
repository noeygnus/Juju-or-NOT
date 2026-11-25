package com.nhyh.joojoo.domain.ranking.repository;

import java.math.BigDecimal;

/**
 * 랭킹 목록 조회 결과 한 행(Spring Data 프로젝션).
 * ranking_snapshots 와 users 를 조인해 화면 표시에 필요한 값만 담는다.
 */
public interface RankingRowProjection {

    Integer getRank();

    Long getCharacterId();

    String getNickname();

    Long getProfit();

    BigDecimal getReturnRate();
}
