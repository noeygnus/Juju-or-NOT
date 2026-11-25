package com.nhyh.joojoo.order.service;

import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 지정가 예약(PENDING) 주문의 종료 처리: 사용자 취소·유효기간 만료. 두 경우 모두 <b>선점(자금/수량)을
 * 해제</b>하고 상태를 전이한다(취소→CANCELLED, 만료→EXPIRED).
 *
 * <p><b>동시성</b>: 주문 행을 먼저 비관적 쓰기 락으로 조회한 뒤 PENDING 상태 가드를 확인해, 체결(settle)·
 * 만료·취소 중 한 쪽만 전이하도록 직렬화한다. 선점 해제를 위한 지갑·보유 행 락은 그다음에 잡는다
 * (락 순서 주문 → 지갑/보유, settle 과 동일).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LimitOrderLifecycleService {

    private final OrderRepository orderRepository;
    private final WalletRepository walletRepository;
    private final HoldingRepository holdingRepository;

    /**
     * 사용자가 자신의 PENDING 예약을 취소한다. 선점을 해제하고 CANCELLED 로 전이한다.
     * 이미 CANCELLED 면 멱등 처리(no-op), PENDING·CANCELLED 외 상태면 취소 불가로 거절한다.
     */
    @Transactional
    public void cancel(Long userId, UUID orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));
        if (!order.getUserId().equals(userId)) {
            throw new CustomException(ErrorCode.ORDER_FORBIDDEN);
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return;   // 멱등: 이미 취소됨
        }
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new CustomException(ErrorCode.ORDER_NOT_CANCELLABLE);
        }
        releaseReservation(order);
        order.markCancelled();
        log.info("Limit order cancelled: orderId={}, userId={}", orderId, userId);
    }

    /**
     * 유효기간이 지난 예약을 만료 처리한다. 선점을 해제하고 EXPIRED 로 전이한다.
     * 이미 PENDING 이 아니면(체결·취소됨 등) 스킵하고 null 을 반환하며, 만료했으면 소유자 userId 를 반환한다
     * (호출부가 자산 현황 push 대상으로 사용).
     */
    @Transactional
    public Long expire(UUID orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.PENDING) {
            return null;   // 이미 체결/취소/만료됨 → 중복 처리 방지
        }
        releaseReservation(order);
        order.markExpired();
        log.info("Limit order expired: orderId={}, userId={}", orderId, order.getUserId());
        return order.getUserId();
    }

    /**
     * 회원 탈퇴 시 사용자의 대기 예약(PENDING)을 모두 선점 해제 후 CANCELLED 로 전이하고, 취소한 건수를 반환한다.
     * 탈퇴 후에도 예약이 남아 매처가 체결하는 것을 막는다. 호출부(탈퇴) 트랜잭션에 참여한다.
     *
     * <p><b>락 순서</b>: 대기 주문 행을 먼저 한 번에 락한 뒤 지갑 → 보유 순으로 선점을 해제한다(settle 과 동일).
     * 주문마다 주문 → 지갑을 번갈아 잡으면, 매처가 다른 주문을 체결하며 지갑을 기다리는 사이 교착될 수 있다.
     */
    @Transactional
    public int cancelAllPending(Long userId) {
        List<Order> pending = orderRepository.findByUserIdAndStatusForUpdate(userId, OrderStatus.PENDING);
        if (pending.isEmpty()) {
            return 0;
        }
        // 매수 선점(지갑)을 먼저, 매도 선점(보유)을 종목 순으로 나중에 해제한다.
        pending.stream()
                .sorted(Comparator.comparing((Order o) -> o.getSide() != OrderSide.BUY)
                        .thenComparing(Order::getStockId))
                .forEach(order -> {
                    releaseReservation(order);
                    order.markCancelled();
                });
        log.info("Pending limit orders cancelled on withdraw: userId={}, count={}", userId, pending.size());
        return pending.size();
    }

    /** 예약의 선점(매수: 지정가×수량 현금 / 매도: 수량)을 해제한다. 트랜잭션 안에서 호출해야 한다. */
    private void releaseReservation(Order order) {
        if (order.getSide() == OrderSide.BUY) {
            Wallet wallet = walletRepository.findByUserIdForUpdate(order.getUserId())
                    .orElseThrow(() -> new CustomException(ErrorCode.WALLET_NOT_FOUND));
            wallet.release(order.getLimitPrice() * order.getQuantity());
        } else {
            Holding holding = holdingRepository
                    .findByUserIdAndStockIdForUpdate(order.getUserId(), order.getStockId())
                    .orElseThrow(() -> new CustomException(ErrorCode.INSUFFICIENT_HOLDING));
            holding.release(order.getQuantity());
        }
    }
}
