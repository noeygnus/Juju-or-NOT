package com.nhyh.joojoo.order.service;

import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.dto.OrderCreateRequest;
import com.nhyh.joojoo.order.dto.OrderCreateResponse;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.OrderType;
import com.nhyh.joojoo.order.metrics.OrderMetrics;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import com.nhyh.joojoo.stock.service.GameQuote;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * 매수/매도 시장가 주문 접수.
 *
 * <p>실제 체결까지 하지 않고, 형식·권한·잔액/보유수량을 사전 검증한 뒤 주문을 ACCEPTED 상태로 접수한다.
 * orderId(UUID)를 멱등성 키로 사용해, 동일 내용 재요청은 기존 주문을 그대로 반환하고
 * 내용이 다른 재사용은 ORDER_ID_CONFLICT 로 거부한다.
 *
 * <p><b>트랜잭션 경계</b>: 실제 INSERT 는 {@link OrderWriter}(REQUIRES_NEW)에서 격리 수행한다.
 * 이래야 동시 중복으로 PK 충돌이 나도 그 트랜잭션만 롤백되고, 여기의 멱등 재조회는
 * 오염되지 않은 커넥션에서 정상 동작한다. (placeOrder 자체는 트랜잭션 경계를 두지 않는다.)
 *
 * <p>접수 이후의 실제 체결(FILLED/REJECTED)은 비동기 체결 파이프라인의 책임이며 본 서비스 범위 밖이다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderWriter orderWriter;
    private final LimitOrderWriter limitOrderWriter;
    private final StockRepository stockRepository;
    private final HoldingRepository holdingRepository;
    private final WalletRepository walletRepository;
    private final UserRepository userRepository;
    private final GameQuoteService gameQuoteService;
    private final GameClock gameClock;
    private final OrderMetrics orderMetrics;

    /**
     * 주문 접수. 여기서는 운영 지표만 계측하고(요청/성공/중복/실패), 실제 접수 로직은
     * {@link #doPlaceOrder}에 위임한다. 성공/중복은 해당 지점에서, 실패는 예외 경로에서
     * outcome(5xx=error, 그 외=rejected)으로 분류해 센다.
     */
    public OrderCreateResponse placeOrder(Long userId, OrderCreateRequest request) {
        orderMetrics.requested();
        try {
            return doPlaceOrder(userId, request);
        } catch (CustomException e) {
            orderMetrics.failed(e.getErrorCode().getStatus());
            throw e;
        } catch (RuntimeException e) {
            // CustomException 이 아닌 예외는 모두 예상치 못한 서버 오류로 본다.
            orderMetrics.failed(HttpStatus.INTERNAL_SERVER_ERROR);
            throw e;
        }
    }

    private OrderCreateResponse doPlaceOrder(Long userId, OrderCreateRequest request) {
        UUID orderId = parseOrderId(request.orderId());
        OrderType orderType = parseOrderType(request.orderType());
        OrderSide side = parseSide(request.side());
        long quantity = validateQuantity(request.quantity());

        requireActiveUser(userId);

        Long stockId = request.stockId();

        // 멱등성(선조회): 이미 접수된 주문이면 내용 비교 후 기존 상태 반환, 다르면 충돌.
        Optional<Order> existing = orderRepository.findById(orderId);
        if (existing.isPresent()) {
            return resolveIdempotent(existing.get(), userId, stockId, side, quantity);
        }

        requireStockExists(stockId);

        return orderType == OrderType.LIMIT
                ? placeLimitOrder(orderId, userId, stockId, side, quantity, request.limitPrice())
                : placeMarketOrder(orderId, userId, stockId, side, quantity);
    }

    /** 시장가: 접수 시점 현재가 스냅샷으로 즉시 체결 파이프라인에 태운다(기존 동작). */
    private OrderCreateResponse placeMarketOrder(
            UUID orderId, Long userId, Long stockId, OrderSide side, long quantity) {
        long price = currentPrice(stockId);
        validateAffordability(userId, stockId, side, quantity, price);

        Order order = Order.accept(orderId, userId, stockId, side, quantity, price);
        try {
            // 독립 트랜잭션에서 INSERT. 실패해도 이 메서드의 후속 로직은 오염되지 않는다.
            orderWriter.insert(order);
        } catch (DataIntegrityViolationException e) {
            // 동시 중복 요청으로 PK 충돌. 오염되지 않은 커넥션에서 재조회하여 멱등 판정으로 수렴시킨다.
            Order concurrent = orderRepository.findById(orderId)
                    .orElseThrow(() -> new CustomException(ErrorCode.ORDER_ID_CONFLICT));
            return resolveIdempotent(concurrent, userId, stockId, side, quantity);
        }

        log.info("Order accepted: orderId={}, userId={}, stockId={}, side={}, qty={}, price={}",
                orderId, userId, stockId, side, quantity, price);

        orderMetrics.success();
        return OrderCreateResponse.from(order);
    }

    /**
     * 지정가 예약: 자금/수량을 선점하고 PENDING 으로 대기시킨다. 즉시 체결하지 않으므로 체결 이벤트를
     * 발행하지 않는다(가격 도달 시 매칭 단계가 체결). 접수는 장중에만 허용하며, 유효기간은 당일 마감이다.
     */
    private OrderCreateResponse placeLimitOrder(
            UUID orderId, Long userId, Long stockId, OrderSide side, long quantity, Long rawLimitPrice) {
        long limitPrice = validateLimitPrice(rawLimitPrice);
        if (!gameClock.isOpen()) {
            throw new CustomException(ErrorCode.MARKET_CLOSED);
        }
        long snapshot = currentPrice(stockId);              // 접수 시점 시장가 스냅샷(참고용)
        Instant expiresAt = gameClock.currentSessionClose().toInstant();

        Order order = Order.acceptLimit(orderId, userId, stockId, side, quantity, snapshot, limitPrice, expiresAt);
        try {
            // 선점 + INSERT 를 한 트랜잭션(REQUIRES_NEW)에서 원자적으로. 실패 시 선점도 함께 롤백된다.
            limitOrderWriter.insertWithReservation(order);
        } catch (DataIntegrityViolationException e) {
            Order concurrent = orderRepository.findById(orderId)
                    .orElseThrow(() -> new CustomException(ErrorCode.ORDER_ID_CONFLICT));
            return resolveIdempotent(concurrent, userId, stockId, side, quantity);
        }

        log.info("Limit order accepted (PENDING): orderId={}, userId={}, stockId={}, side={}, qty={}, limit={}, expiresAt={}",
                orderId, userId, stockId, side, quantity, limitPrice, expiresAt);

        orderMetrics.success();
        return OrderCreateResponse.from(order);
    }

    /**
     * 동일 orderId 재요청이 같은 내용이면 기존 주문 상태를 반환하고(멱등=중복), 다르면 충돌로 거부한다.
     * 선조회·동시성 PK충돌 재조회 두 경로 모두 이 메서드를 거치므로 여기서 중복을 계측한다.
     */
    private OrderCreateResponse resolveIdempotent(
            Order existing, Long userId, Long stockId, OrderSide side, long quantity) {
        if (existing.matches(userId, stockId, side, quantity)) {
            orderMetrics.duplicate();
            return OrderCreateResponse.from(existing);
        }
        throw new CustomException(ErrorCode.ORDER_ID_CONFLICT);
    }

    private void validateAffordability(
            Long userId, Long stockId, OrderSide side, long quantity, long price) {
        if (side == OrderSide.BUY) {
            Wallet wallet = walletRepository.findById(userId)
                    .orElseThrow(() -> new CustomException(ErrorCode.WALLET_NOT_FOUND));
            long required;
            try {
                required = Math.multiplyExact(price, quantity);
            } catch (ArithmeticException overflow) {
                // 필요 금액이 long 범위를 넘길 만큼 크면 잔액으로 감당 불가로 간주한다.
                throw new CustomException(ErrorCode.INSUFFICIENT_BALANCE);
            }
            // 예약(지정가)으로 선점된 금액은 제외한 가용현금 기준으로 검증한다(선점분 이중 사용 방지).
            if (wallet.availableBalance() < required) {
                throw new CustomException(ErrorCode.INSUFFICIENT_BALANCE);
            }
        } else {
            // 예약 매도로 선점된 수량은 제외한 가용수량 기준으로 검증한다.
            long available = holdingRepository.findByUserIdAndStockId(userId, stockId)
                    .map(Holding::availableQuantity)
                    .orElse(0L);
            if (available < quantity) {
                throw new CustomException(ErrorCode.INSUFFICIENT_HOLDING);
            }
        }
    }

    private long currentPrice(Long stockId) {
        return gameQuoteService.currentQuote(stockId)
                .map(GameQuote::currentPrice)
                .orElseThrow(() -> new CustomException(ErrorCode.MARKET_DATA_NOT_FOUND));
    }

    private void requireActiveUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_ACTIVE));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new CustomException(ErrorCode.USER_NOT_ACTIVE);
        }
    }

    private void requireStockExists(Long stockId) {
        if (stockId == null || !stockRepository.existsById(stockId)) {
            throw new CustomException(ErrorCode.STOCK_NOT_FOUND);
        }
    }

    private UUID parseOrderId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new CustomException(ErrorCode.INVALID_ORDER_ID);
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new CustomException(ErrorCode.INVALID_ORDER_ID);
        }
    }

    /** 주문 유형 파싱. 하위호환을 위해 생략(null/blank)하면 MARKET 으로 간주한다. */
    private OrderType parseOrderType(String raw) {
        if (raw == null || raw.isBlank()) {
            return OrderType.MARKET;
        }
        try {
            return OrderType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CustomException(ErrorCode.INVALID_ORDER_TYPE);
        }
    }

    /** 지정가는 1원 이상이어야 한다. */
    private long validateLimitPrice(Long limitPrice) {
        if (limitPrice == null || limitPrice < 1) {
            throw new CustomException(ErrorCode.INVALID_LIMIT_PRICE);
        }
        return limitPrice;
    }

    private OrderSide parseSide(String raw) {
        if (raw == null) {
            throw new CustomException(ErrorCode.INVALID_SIDE);
        }
        try {
            return OrderSide.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CustomException(ErrorCode.INVALID_SIDE);
        }
    }

    private long validateQuantity(Long quantity) {
        if (quantity == null || quantity < 1) {
            throw new CustomException(ErrorCode.INVALID_QUANTITY);
        }
        return quantity;
    }
}
