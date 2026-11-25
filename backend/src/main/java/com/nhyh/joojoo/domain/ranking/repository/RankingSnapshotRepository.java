package com.nhyh.joojoo.domain.ranking.repository;

import com.nhyh.joojoo.domain.ranking.entity.RankingSnapshot;
import com.nhyh.joojoo.domain.ranking.entity.RankingSnapshotId;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RankingSnapshotRepository
        extends JpaRepository<RankingSnapshot, RankingSnapshotId> {

    /** "오늘" 랭킹 행을 재계산·upsert 할 때, 그리고 내 순위(myRanking) 조회 시 기존 행을 찾는다. */
    Optional<RankingSnapshot> findByRankingDateAndUserId(LocalDate rankingDate, Long userId);

    /** 가장 최근 랭킹 스냅샷 날짜. 없으면(=아직 미준비) empty. 조회는 항상 이 최신 날짜 기준으로 한다. */
    @Query("select max(r.rankingDate) from RankingSnapshot r")
    Optional<LocalDate> findLatestRankingDate();

    /** 특정 유저의 [from, to] 기간 랭킹 스냅샷을 날짜 오름차순으로 조회한다. (내 랭킹 변동 그래프용) */
    List<RankingSnapshot> findByUserIdAndRankingDateBetweenOrderByRankingDateAsc(
            Long userId, LocalDate from, LocalDate to);

    /** 특정 날짜의 전체 랭킹 스냅샷. Redis 콜드스타트 워밍업(최신 스냅샷을 그대로 복사)에 쓴다. */
    List<RankingSnapshot> findByRankingDate(LocalDate rankingDate);

    /**
     * 손익금(profit) 내림차순 랭킹 한 페이지. nickname 부분 일치(대소문자 무시)로 검색한다.
     * 검색이 없을 땐 빈 문자열을 넘겨 like '%%' 로 전체를 매치한다(널 파라미터 타입 추론 문제 회피).
     * 검색 여부와 무관하게 rank 는 스냅샷에 저장된 실제 순위(profit_rank)를 그대로 내려준다.
     */
    @Query("select r.profitRank as rank, u.characterId as characterId, u.nickname as nickname, "
            + "r.profit as profit, r.returnRate as returnRate "
            + "from RankingSnapshot r join User u on u.id = r.userId "
            + "where r.rankingDate = :date "
            + "and u.status = com.nhyh.joojoo.domain.user.entity.UserStatus.ACTIVE "
            + "and lower(u.nickname) like lower(concat('%', :nickname, '%')) escape '!' "
            + "order by r.profitRank asc")
    Page<RankingRowProjection> findProfitRanking(@Param("date") LocalDate date,
                                                 @Param("nickname") String nickname,
                                                 Pageable pageable);

    /**
     * 수익률(returnRate) 내림차순 랭킹 한 페이지. nickname 부분 일치(대소문자 무시)로 검색한다.
     * 검색이 없을 땐 빈 문자열을 넘겨 like '%%' 로 전체를 매치한다.
     * rank 는 스냅샷에 저장된 실제 순위(return_rate_rank)를 내려준다.
     */
    @Query("select r.returnRateRank as rank, u.characterId as characterId, u.nickname as nickname, "
            + "r.profit as profit, r.returnRate as returnRate "
            + "from RankingSnapshot r join User u on u.id = r.userId "
            + "where r.rankingDate = :date "
            + "and u.status = com.nhyh.joojoo.domain.user.entity.UserStatus.ACTIVE "
            + "and lower(u.nickname) like lower(concat('%', :nickname, '%')) escape '!' "
            + "order by r.returnRateRank asc")
    Page<RankingRowProjection> findReturnRateRanking(@Param("date") LocalDate date,
                                                     @Param("nickname") String nickname,
                                                     Pageable pageable);
}
