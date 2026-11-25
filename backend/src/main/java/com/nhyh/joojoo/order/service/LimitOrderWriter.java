package com.nhyh.joojoo.order.service;

import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 지정가 예약 주문의 <b>자금/수량 선점 + 주문 INSERT</b>를 하나의 독립 트랜잭션(REQUIRES_NEW)에서
 * 원자적으로 수행한다.
 *
 * <p>선점과 INSERT 를 같은 트랜잭션 경계에 두는 이유: PK 충돌 등으로 INSERT 가 실패하면 선점도 함께
 * 롤백되어야 "돈/수량만 잠기고 주문은 없는" 불일치가 생기지 않는다. REQUIRES_NEW 로 격리하므로 실패 시
 * 이 트랜잭션만 롤백되고, 호출부(OrderService)는 오염되지 않은 커넥션에서 멱등 재조회를 이어갈 수 있다.
 *
 * <p>시장가와 달리 접수 즉시 체결하지 않으므로 체결 요청(outbox ORDER_ACCEPTED)을 기록하지 않는다.
 * 체결은 가격 도달을 감지하는 매칭 단계(LimitOrderMatcher)의 책임이다.
 *
 * <p><b>동시성</b>: 지갑·보유 행을 비관적 쓰기 락으로 조회해, 같은 사용자의 동시 접수가 가용현금/가용수량을
 * 이중으로 선점하지 못하도록 직렬화한다.
 */
@Component
@RequiredArgsConstructor
public class LimitOrderWriter {

    private final OrderRepository orderRepository;
    private final WalletRepository walletRepository;
    private final HoldingRepository holdingRepository;

    /**
     * 예약 주문을 선점과 함께 저장한다. 가용현금/가용수량이 부족하면 CustomException 으로 거절하고,
     * 중복 PK 면 {@code DataIntegrityViolationException} 을 던진다(호출부가 멱등 판정으로 수렴시킨다).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insertWithReservation(Order order) {
        if (order.getSide() == OrderSide.BUY) {
            reserveCash(order);
        } else {
            reserveShares(order);
        }
        orderRepository.saveAndFlush(order);
    }

    private void reserveCash(Order order) {
        long amount;
        try {
            amount = Math.multiplyExact(order.getLimitPrice(), order.getQuantity());
        } catch (ArithmeticException overflow) {
            // 선점 필요액이 long 범위를 넘길 만큼 크면 가용현금으로 감당 불가로 간주한다.
            throw new CustomException(ErrorCode.INSUFFICIENT_BALANCE);
        }
        Wallet wallet = walletRepository.findByUserIdForUpdate(order.getUserId())
                .orElseThrow(() -> new CustomException(ErrorCode.WALLET_NOT_FOUND));
        if (!wallet.canReserve(amount)) {
            throw new CustomException(ErrorCode.INSUFFICIENT_BALANCE);
        }
        wallet.reserve(amount);
    }

    private void reserveShares(Order order) {
        Holding holding = holdingRepository
                .findByUserIdAndStockIdForUpdate(order.getUserId(), order.getStockId())
                .orElse(null);
        if (holding == null || !holding.canReserve(order.getQuantity())) {
            throw new CustomException(ErrorCode.INSUFFICIENT_HOLDING);
        }
        holding.reserve(order.getQuantity());
    }
}
