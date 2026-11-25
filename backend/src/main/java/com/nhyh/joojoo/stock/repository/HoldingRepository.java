package com.nhyh.joojoo.stock.repository;

import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.entity.HoldingId;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface HoldingRepository extends JpaRepository<Holding, HoldingId> {

    /** 사용자의 전체 보유 목록. (보유 자산 상세 조회에서 사용) */
    List<Holding> findByUserId(Long userId);

    /**
     * 현재 보유 수량이 있는(quantity &gt; 0) 활성(ACTIVE) 사용자 ID 목록(중복 제거).
     * 시세 변동 기반 자산 실시간 push 의 대상(보유자)을 고를 때 사용한다.
     * 탈퇴(WITHDRAWN) 사용자는 보유 이력이 보존돼도 접속·조회가 불가하므로 대상에서 제외한다.
     */
    @Query("select distinct h.userId from Holding h join User u on u.id = h.userId "
            + "where h.quantity > 0 "
            + "and u.status = com.nhyh.joojoo.domain.user.entity.UserStatus.ACTIVE")
    List<Long> findDistinctActiveUserIdsWithHoldings();

    Optional<Holding> findByUserIdAndStockId(Long userId, Long stockId);

    /**
     * 체결 시 보유 수량 증감을 위해 보유 행을 비관적 쓰기 락(SELECT ... FOR UPDATE)으로 조회한다.
     * 같은 (사용자, 종목)의 동시 체결이 보유 수량을 이중으로 사용하지 못하도록 직렬화한다. (트랜잭션 내에서 호출)
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Holding h where h.userId = :userId and h.stockId = :stockId")
    Optional<Holding> findByUserIdAndStockIdForUpdate(@Param("userId") Long userId,
                                                      @Param("stockId") Long stockId);
}
