package com.nhyh.joojoo.order.repository;

import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    /**
     * 상태 전이(체결·만료·취소)를 위해 주문 행을 비관적 쓰기 락(SELECT ... FOR UPDATE)으로 조회한다.
     * 같은 지정가 주문을 체결·만료·취소가 동시에 노릴 때 한 쪽만 상태 가드를 통과하도록 직렬화한다.
     * 락 순서는 주문 → 지갑/보유 로 고정한다(데드락 방지). (트랜잭션 내에서 호출)
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderId = :orderId")
    Optional<Order> findByIdForUpdate(@Param("orderId") UUID orderId);

    /**
     * 특정 상태의 주문 목록. 매칭 스케줄러가 PENDING(지정가 예약)을 훑을 때 사용한다.
     * status='PENDING' 부분 인덱스로 대기 주문만 가볍게 조회된다.
     */
    List<Order> findByStatus(OrderStatus status);

    /**
     * 유효기간이 지난(threshold 이하) 특정 상태의 주문 목록. 만료 sweeper 가 PENDING 을 훑을 때 사용한다.
     * status='PENDING' + expires_at 부분 인덱스로 지원된다.
     */
    List<Order> findByStatusAndExpiresAtLessThanEqual(OrderStatus status, Instant threshold);

    /** 사용자의 특정 상태 주문 목록(최신순). 내 미체결 예약(PENDING) 목록 조회에 사용한다. */
    List<Order> findByUserIdAndStatusOrderByCreatedAtDesc(Long userId, OrderStatus status);

    /**
     * 사용자의 특정 상태 주문을 비관적 쓰기 락으로 한 번에 조회한다. 회원 탈퇴 시 대기 예약(PENDING)을
     * 일괄 취소할 때 사용한다. 주문 행을 먼저 모두 잡아 락 순서(주문 → 지갑/보유)를 지킨다. (트랜잭션 내에서 호출)
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.userId = :userId and o.status = :status order by o.orderId")
    List<Order> findByUserIdAndStatusForUpdate(@Param("userId") Long userId,
                                               @Param("status") OrderStatus status);
}
