package com.nhyh.joojoo.domain.ranking.writer;

import java.time.LocalDate;
import java.util.List;

/**
 * 계산이 끝난 랭킹을 저장소에 기록하는 경계.
 *
 * <p>지금은 RDB 구현({@link RankingSnapshotRdbWriter})만 있지만, 이후 Redis Sorted Set 구현으로
 * 교체·병행할 수 있도록 스케줄러(계산)와 저장 방식을 분리한다. 조회 측의 RankingStore 와 짝을 이룬다.
 */
public interface RankingSnapshotWriter {

    /** 지정 날짜의 랭킹을 전부 갱신(upsert)한다. */
    void writeAll(LocalDate rankingDate, List<RankingEntry> entries);
}
