package com.nhyh.joojoo.order.repository;

import com.nhyh.joojoo.order.entity.Trade;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TradeRepository extends JpaRepository<Trade, Long> {

    /**
     * 유저의 전체 기간 체결 내역을 조회한다. (자산 거래 내역 전체 조회용)
     * trades 행은 체결(FILLED) 시에만 생성되므로 별도 상태 필터 없이 그대로 체결 내역이 된다.
     */
    List<Trade> findByUserId(Long userId);

    /**
     * 유저의 체결 내역을 [from, to) 구간으로 조회한다. (자산 거래 내역 날짜별 조회용)
     * from/to 는 항상 non-null 이다. 전체 조회는 {@link #findByUserId(Long)} 를 쓴다.
     * (null 파라미터를 조건 분기 쿼리로 넘기면 PostgreSQL 이 타입을 추론하지 못해 실패하므로 분리한다)
     */
    @Query("select t from Trade t where t.userId = :userId "
            + "and t.tradedAt >= :from and t.tradedAt < :to")
    List<Trade> findUserTradesBetween(@Param("userId") Long userId,
                                      @Param("from") Instant from,
                                      @Param("to") Instant to);

    /**
     * 매매(체결) 이력이 한 번이라도 있는 유저 ID 집합. (랭킹에서 실거래 없는 유저를 제외하기 위한 배치 조회)
     * trades 행은 체결 시에만 생기므로 여기에 있으면 곧 "실제 매매한 유저"다.
     */
    @Query("select distinct t.userId from Trade t")
    List<Long> findDistinctUserIds();
}
