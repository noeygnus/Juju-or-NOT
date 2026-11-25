package com.nhyh.joojoo.domain.ranking.repository;

import com.nhyh.joojoo.domain.ranking.entity.PortfolioDailySnapshot;
import com.nhyh.joojoo.domain.ranking.entity.PortfolioDailySnapshotId;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PortfolioDailySnapshotRepository
        extends JpaRepository<PortfolioDailySnapshot, PortfolioDailySnapshotId> {

    /** "오늘" 행을 재계산·upsert 할 때 기존 행을 조회한다. */
    Optional<PortfolioDailySnapshot> findBySnapshotDateAndUserId(LocalDate snapshotDate, Long userId);

    /**
     * 지정 날짜의 전 유저 일별 스냅샷. 랭킹 스냅샷 갱신이 "오늘" 행을 유저별로 조회하지 않고(N+1 회피)
     * 한 번에 읽어 갱신/신규 여부를 가를 때 쓴다.
     */
    List<PortfolioDailySnapshot> findBySnapshotDate(LocalDate snapshotDate);

    /**
     * 유저별로 before 이전(배타) 가장 최근 일별 스냅샷을 1행씩 읽는다(= 직전 구간의 종료 스냅샷, 직전 기준자산).
     * 랭킹 스냅샷 갱신이 유저마다 전체 이력을 읽던 것(N+1)을 대신한다. 이력이 없는 유저는 결과에 없다.
     *
     * <p>유저별 최신 날짜를 GROUP BY 로 한 번에 구해 (userId, 날짜) 튜플로 매칭한다. 행마다 max 를 다시 구하는
     * 상관 서브쿼리는 이력 행 수만큼 서브쿼리가 돌아(1만 명 × 31일 = 31만 회) 약 3초가 걸렸다(→ 약 50ms).
     */
    @Query("select p from PortfolioDailySnapshot p "
            + "where (p.userId, p.snapshotDate) in (select p2.userId, max(p2.snapshotDate) "
            + "from PortfolioDailySnapshot p2 where p2.snapshotDate < :before group by p2.userId)")
    List<PortfolioDailySnapshot> findLatestBefore(@Param("before") LocalDate before);

    /** 직전 기준자산 산정·일별 이력 보관을 위해 한 유저의 일별 이력 전체를 날짜순으로 읽는다. */
    List<PortfolioDailySnapshot> findByUserIdOrderBySnapshotDateAsc(Long userId);

    /** 손익 캘린더용: 한 유저의 지정 기간 [from, to] 일별 스냅샷을 날짜 오름차순으로 읽는다. */
    List<PortfolioDailySnapshot> findByUserIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
            Long userId, LocalDate from, LocalDate to);
}
