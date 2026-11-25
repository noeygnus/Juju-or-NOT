package com.nhyh.joojoo.domain.ranking.writer;

import com.nhyh.joojoo.domain.ranking.entity.RankingSnapshot;
import com.nhyh.joojoo.domain.ranking.repository.RankingSnapshotRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 랭킹을 ranking_snapshots 테이블에 upsert 하는 기본 구현.
 *
 * <p>스케줄러의 트랜잭션 안에서 호출되므로, 기존 행은 영속 상태에서 update() 로 변경 감지에 맡기고
 * 없으면 새로 저장한다. (하루 1행 = (ranking_date, user_id))
 *
 * <p>기존 행은 날짜 기준으로 <b>한 번에</b> 읽는다. 유저마다 조회하면(N+1) 조회 직전마다 자동 flush 가 트랜잭션에
 * 쌓인 영속 엔티티 전체를 변경 감지해, 비용이 유저 수의 제곱으로 늘어난다.
 */
@Component
@Primary
@RequiredArgsConstructor
public class RankingSnapshotRdbWriter implements RankingSnapshotWriter {

    private final RankingSnapshotRepository rankingSnapshotRepository;

    @Override
    public void writeAll(LocalDate rankingDate, List<RankingEntry> entries) {
        Map<Long, RankingSnapshot> existingByUser = new HashMap<>();
        for (RankingSnapshot row : rankingSnapshotRepository.findByRankingDate(rankingDate)) {
            existingByUser.put(row.getUserId(), row);
        }

        List<RankingSnapshot> created = new ArrayList<>();
        for (RankingEntry e : entries) {
            RankingSnapshot row = existingByUser.get(e.userId());
            if (row != null) {
                row.update(e.profit(), e.returnRate(), e.profitRank(), e.returnRateRank());
            } else {
                created.add(RankingSnapshot.of(rankingDate, e.userId(), e.profit(), e.returnRate(),
                        e.profitRank(), e.returnRateRank()));
            }
        }
        rankingSnapshotRepository.saveAll(created);
    }
}
