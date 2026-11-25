package com.nhyh.joojoo.domain.wallet.repository;

import com.nhyh.joojoo.domain.wallet.entity.MoneyTransaction;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransactionType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MoneyTransactionRepository extends JpaRepository<MoneyTransaction, Long> {

    /**
     * 멱등성 키(request_id)로 기존 변동 기록을 조회한다.
     */
    Optional<MoneyTransaction> findByRequestId(UUID requestId);

    /**
     * 특정 유저의, since 이후(배타적) 유형별 변동액 합계. (직전 스냅샷 이후 들어온 코인 유입액 산정용)
     * 직전 스냅샷의 총자산은 그 시점까지의 유입을 이미 반영하므로, 그 이후 유입만 세어 성과에서 제외한다.
     */
    @Query("select coalesce(sum(m.changeAmount), 0) "
            + "from MoneyTransaction m "
            + "where m.userId = :userId and m.transactionType = :type and m.transactedAt > :since")
    long sumSince(@Param("type") MoneyTransactionType type,
                  @Param("userId") Long userId,
                  @Param("since") Instant since);

    /**
     * 유저별로 "before 이전(배타) 가장 최근 일별 스냅샷의 갱신 시각" 이후(배타) 유형별 변동액을 합산한다.
     * {@link #sumSince}를 유저마다 호출하던 것(N+1)을 한 쿼리로 대신한다(랭킹 스냅샷 갱신용). 기준 스냅샷은
     * {@code PortfolioDailySnapshotRepository#findLatestBefore}와 같은 규칙으로 고른다.
     * 직전 스냅샷이 없거나 그 이후 변동이 없는 유저는 결과에 없다(호출측에서 0 으로 본다).
     */
    @Query("select m.userId as userId, coalesce(sum(m.changeAmount), 0) as total "
            + "from MoneyTransaction m, PortfolioDailySnapshot p "
            + "where p.userId = m.userId and m.transactionType = :type and m.transactedAt > p.updatedAt "
            + "and (p.userId, p.snapshotDate) in (select p2.userId, max(p2.snapshotDate) "
            + "from PortfolioDailySnapshot p2 where p2.snapshotDate < :before group by p2.userId) "
            + "group by m.userId")
    List<UserRewardSum> sumSinceLatestSnapshotBefore(@Param("type") MoneyTransactionType type,
                                                     @Param("before") LocalDate before);

    /**
     * 전체 기간 동안 유형별 변동액을 유저별로 합산한다. (누적 투입원금 = 총 코인 유입액 산정용)
     */
    @Query("select m.userId as userId, coalesce(sum(m.changeAmount), 0) as total "
            + "from MoneyTransaction m where m.transactionType = :type group by m.userId")
    List<UserRewardSum> sumByUser(@Param("type") MoneyTransactionType type);

    /**
     * 특정 유저의 전체 기간 유형별 변동액 합계. (자산 현황의 누적 유입액 = totalPnl 산정에 사용)
     * 그룹 조회(sumByUser)와 달리 단일 유저만 합산한다.
     */
    @Query("select coalesce(sum(m.changeAmount), 0) "
            + "from MoneyTransaction m "
            + "where m.userId = :userId and m.transactionType = :type")
    long sumByTypeAndUser(@Param("type") MoneyTransactionType type,
                          @Param("userId") Long userId);

    /**
     * 유저의 전체 기간 게임 보상 내역을 조회한다. (자산 거래 내역 전체 조회용)
     */
    @Query("select m from MoneyTransaction m where m.userId = :userId "
            + "and m.transactionType = com.nhyh.joojoo.domain.wallet.entity.MoneyTransactionType.GAME_REWARD")
    List<MoneyTransaction> findUserGameRewards(@Param("userId") Long userId);

    /**
     * 유저의 게임 보상 내역을 [from, to) 구간으로 조회한다. (자산 거래 내역 날짜별 조회용)
     * from/to 는 항상 non-null 이다. 전체 조회는 {@link #findUserGameRewards(Long)} 를 쓴다.
     * (null 파라미터를 조건 분기 쿼리로 넘기면 PostgreSQL 이 타입을 추론하지 못해 실패하므로 분리한다)
     */
    @Query("select m from MoneyTransaction m where m.userId = :userId "
            + "and m.transactionType = com.nhyh.joojoo.domain.wallet.entity.MoneyTransactionType.GAME_REWARD "
            + "and m.transactedAt >= :from and m.transactedAt < :to")
    List<MoneyTransaction> findUserGameRewardsBetween(@Param("userId") Long userId,
                                                      @Param("from") Instant from,
                                                      @Param("to") Instant to);
}
