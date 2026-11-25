package com.nhyh.joojoo.order.service;

import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.dto.OrderResultEvent;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.entity.OrderType;
import com.nhyh.joojoo.order.entity.RejectReason;
import com.nhyh.joojoo.order.entity.Trade;
import com.nhyh.joojoo.order.messaging.OrderFilledOutboxWriter;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.order.repository.TradeRepository;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.service.GameQuote;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 접수(ACCEPTED)된 주문을 실제로 체결한다.
 *
 * <p>체결 시점의 현재가로 최종 검증 후, 성공하면 Trade 기록·보유/잔액 반영·ORDERS.status=FILLED,
 * 실패하면 REJECTED(reason) 로 전이하고, 사용자에게 전달할 결과 이벤트를 반환한다.
 *
 * <p><b>동시성</b>: 지갑·보유 행을 비관적 쓰기 락으로 조회해, 같은 사용자의 동시 체결이 잔액/보유를
 * 이중으로 사용하지 못하도록 직렬화한다. <b>중복 체결·만료/취소와의 경합</b>은 주문 행을 먼저 비관적 락으로
 * 조회한 뒤 상태 가드(ACCEPTED/PENDING)를 확인해 막는다. 락 순서는 주문 → 지갑/보유 다.
 *
 * <p><b>락 순서</b>: 매수·매도 모두 <b>지갑 → 보유</b> 순으로 락을 잡는다. 순서가 경로마다 다르면 같은
 * 사용자의 시장가 매수·매도가 비동기 스레드에서 동시에 체결될 때 서로의 락을 기다리며 교착(deadlock)에
 * 빠지고, PostgreSQL 이 한쪽을 abort 해 그 주문이 ACCEPTED 로 남는다. 락을 추가하는 경로도 이 순서를 지킬 것.
 *
 * <p><b>발행 분리</b>: 결과 WebSocket 발행은 이 트랜잭션 안에서 하지 않고 SettlementOutcome 으로
 * 반환만 한다. 호출부가 커밋 이후 발행하므로, 발행 실패가 체결 트랜잭션을 되돌리지 않는다.
 *
 * <p><b>체결 이벤트</b>: 체결(FILLED)되면 같은 트랜잭션에서 ORDER_FILLED 를 outbox 에 기록한다(가격 임팩트 입력).
 * 시장가(Kafka 컨슈머)·지정가(매처) 모두 이 서비스를 거치므로 한 곳에서 빠짐없이 남는다. 거절은 기록하지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderSettlementService {

    private final OrderRepository orderRepository;
    private final TradeRepository tradeRepository;
    private final WalletRepository walletRepository;
    private final HoldingRepository holdingRepository;
    private final GameQuoteService gameQuoteService;
    private final GameClock gameClock;
    private final OrderFilledOutboxWriter orderFilledOutboxWriter;

    /**
     * 주문을 체결한다. 대상은 시장가 접수(ACCEPTED)와 지정가 예약(PENDING)이며, 그 외 상태이거나 없으면
     * null 을 반환한다. 지정가는 체결 시점에도 crossing 을 재확인해, 조건을 벗어났으면 체결하지 않고
     * 대기(PENDING)를 유지한다(다음 틱에 재평가).
     */
    @Transactional
    public SettlementOutcome settle(UUID orderId) {
        // 주문 행을 먼저 락한 뒤 상태를 확인한다. 지정가는 매처(체결)·만료·사용자 취소가 같은 주문을 동시에
        // 노릴 수 있어, 락 없이 확인하면 둘 다 PENDING 을 보고 이중 처리(체결 + 선점 해제)된다.
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null || !isSettleable(order.getStatus())) {
            return null;   // 존재하지 않거나 이미 체결/취소/만료됨 → 중복 처리 방지
        }

        Optional<GameQuote> quote = gameQuoteService.currentQuote(order.getStockId());
        if (quote.isEmpty()) {
            // 지정가 예약은 현재가를 못 읽으면 이번엔 체결하지 않고 대기 유지(선점 유지). 시장가는 기존대로 거절.
            return order.getOrderType() == OrderType.LIMIT
                    ? null
                    : reject(order, RejectReason.MARKET_DATA_UNAVAILABLE);
        }
        long executedPrice = quote.get().currentPrice();

        // 지정가는 체결 시점에도 crossing(매수 현재가≤지정가 / 매도 현재가≥지정가)을 재확인한다.
        // 매칭 감지와 체결 사이 가격이 되돌아갔으면 이번엔 체결하지 않고 대기를 유지한다.
        if (order.getOrderType() == OrderType.LIMIT && !crossed(order, executedPrice)) {
            return null;
        }

        OffsetDateTime executedAt = gameClock.now().toOffsetDateTime();
        return order.getSide() == OrderSide.BUY
                ? settleBuy(order, executedPrice, executedAt)
                : settleSell(order, executedPrice, executedAt);
    }

    /** 체결 가능한 상태: 시장가 접수(ACCEPTED) 또는 지정가 예약 대기(PENDING). */
    private boolean isSettleable(OrderStatus status) {
        return status == OrderStatus.ACCEPTED || status == OrderStatus.PENDING;
    }

    /** 지정가 crossing 조건: 매수는 현재가 ≤ 지정가, 매도는 현재가 ≥ 지정가일 때 참. */
    private boolean crossed(Order order, long price) {
        long limit = order.getLimitPrice();
        return order.getSide() == OrderSide.BUY ? price <= limit : price >= limit;
    }

    private SettlementOutcome settleBuy(Order order, long executedPrice, OffsetDateTime executedAt) {
        long required;
        try {
            required = Math.multiplyExact(executedPrice, order.getQuantity());
        } catch (ArithmeticException overflow) {
            return reject(order, RejectReason.INSUFFICIENT_BALANCE);
        }

        Wallet wallet = walletRepository.findByUserIdForUpdate(order.getUserId()).orElse(null);
        if (wallet == null) {
            // ACTIVE 사용자는 온보딩 시 지갑이 생성되므로 없어선 안 된다(데이터 이상). 진단을 위해 경고를
            // 남기고, 실제로 쓸 돈이 없으므로 잔액 부족으로 거절한다.
            log.warn("Wallet missing for user during settlement: userId={}, orderId={}",
                    order.getUserId(), order.getOrderId());
            return reject(order, RejectReason.INSUFFICIENT_BALANCE);
        }
        if (order.getOrderType() == OrderType.LIMIT) {
            // 지정가: 접수 때 (지정가×수량)을 이미 선점했다. 실제 체결액(현재가×수량)만 차감하고 선점을
            // 해제하면, 지정가와 체결가의 차액이 자동으로 가용현금으로 환원된다. (체결가 ≤ 지정가 보장)
            wallet.debit(required);
            wallet.release(reservedCash(order));
        } else {
            // 시장가: 예약분 제외 가용현금 기준으로 검증한 뒤 차감(예약분 침범 방지).
            if (wallet.availableBalance() < required) {
                return reject(order, RejectReason.INSUFFICIENT_BALANCE);
            }
            wallet.debit(required);
        }

        Holding holding = holdingRepository
                .findByUserIdAndStockIdForUpdate(order.getUserId(), order.getStockId())
                .orElse(null);
        if (holding == null) {
            holdingRepository.save(Holding.open(
                    order.getUserId(), order.getStockId(), order.getQuantity(), executedPrice));
        } else {
            holding.increase(order.getQuantity(), executedPrice);
        }
        return fill(order, executedPrice, executedAt);
    }

    private SettlementOutcome settleSell(Order order, long executedPrice, OffsetDateTime executedAt) {
        // 락 순서(지갑 → 보유)를 settleBuy 와 맞추기 위해, 대금 적립에 쓰는 지갑을 보유보다 먼저 락한다.
        Optional<Wallet> lockedWallet = walletRepository.findByUserIdForUpdate(order.getUserId());
        Holding holding = holdingRepository
                .findByUserIdAndStockIdForUpdate(order.getUserId(), order.getStockId())
                .orElse(null);
        if (order.getOrderType() == OrderType.LIMIT) {
            // 지정가: 접수 때 수량을 선점했다. 보유를 차감하고 선점도 함께 해제한다.
            // (선점이 있으므로 보유 부족은 정상 불변식에선 도달 불가한 방어적 가드다.)
            if (holding == null || holding.getQuantity() < order.getQuantity()) {
                return reject(order, RejectReason.INSUFFICIENT_HOLDING);
            }
            holding.decrease(order.getQuantity());
            holding.release(order.getQuantity());
        } else {
            // 시장가: 예약분 제외 가용수량 기준으로 검증한다(선점분 이중 매도 방지).
            if (holding == null || holding.availableQuantity() < order.getQuantity()) {
                return reject(order, RejectReason.INSUFFICIENT_HOLDING);
            }
            holding.decrease(order.getQuantity());
        }

        // 매수와 달리 매도 대금 오버플로우는 업무적 거절 사유가 없다(보유는 충분). 사실상 도달 불가한
        // 방어적 가드로, 혹시라도 넘치면 잔액을 오염시키는 대신 예외로 드러낸다.
        long proceeds = Math.multiplyExact(executedPrice, order.getQuantity());
        // 지갑이 없으면(데이터 이상) 체결이 확정된 이 시점에만 생성한다 — 거절 경로에서 빈 지갑을 만들지 않는다.
        Wallet wallet = lockedWallet
                .orElseGet(() -> walletRepository.save(Wallet.createEmpty(order.getUserId())));
        wallet.deposit(proceeds);
        return fill(order, executedPrice, executedAt);
    }

    /** 지정가 매수 접수 시 선점한 금액(지정가×수량). 접수 때 오버플로 검증을 통과했으므로 곱은 long 범위 안이다. */
    private long reservedCash(Order order) {
        return order.getLimitPrice() * order.getQuantity();
    }

    private SettlementOutcome fill(Order order, long executedPrice, OffsetDateTime executedAt) {
        tradeRepository.save(Trade.of(order.getOrderId(), order.getUserId(), order.getStockId(),
                order.getSide(), order.getQuantity(), executedPrice, executedAt.toInstant()));
        order.markFilled();
        orderFilledOutboxWriter.record(order, executedPrice, executedAt.toInstant());
        log.info("Order filled: orderId={}, userId={}, side={}, qty={}, price={}",
                order.getOrderId(), order.getUserId(), order.getSide(), order.getQuantity(), executedPrice);
        return new SettlementOutcome(order.getUserId(),
                OrderResultEvent.filled(order.getOrderId(), order.getStockId(), order.getSide(),
                        order.getQuantity(), executedPrice, executedAt));
    }

    private SettlementOutcome reject(Order order, RejectReason reason) {
        order.markRejected(reason);
        log.info("Order rejected: orderId={}, userId={}, reason={}",
                order.getOrderId(), order.getUserId(), reason);
        return new SettlementOutcome(order.getUserId(),
                OrderResultEvent.rejected(order.getOrderId(), order.getStockId(), order.getSide(),
                        order.getQuantity(), reason));
    }
}
