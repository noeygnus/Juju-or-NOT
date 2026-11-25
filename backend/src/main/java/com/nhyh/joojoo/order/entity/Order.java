package com.nhyh.joojoo.order.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

/** 매수/매도 주문. order_id(UUID)를 PK 로 멱등성을 보장한다. */
@Entity
@Table(name = "orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order extends BaseEntity implements Persistable<UUID> {

    @Id
    @Column(name = "order_id", columnDefinition = "uuid")
    private UUID orderId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", nullable = false, length = 10)
    private OrderType orderType;

    @Enumerated(EnumType.STRING)
    @Column(name = "side", nullable = false, length = 4)
    private OrderSide side;

    @Column(name = "quantity", nullable = false)
    private Long quantity;

    // 접수 시점의 시장가 스냅샷(원). 최종 체결가는 체결 단계에서 다시 결정된다.
    @Column(name = "price", nullable = false)
    private Long price;

    // 지정가(원). LIMIT 주문에서 사용자가 원하는 체결 기준 가격. MARKET 은 null.
    @Column(name = "limit_price")
    private Long limitPrice;

    // 예약 유효기간(당일 마감). 이 시각까지 미체결이면 만료된다. MARKET 은 null.
    @Column(name = "expires_at")
    private Instant expiresAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OrderStatus status;

    // 체결 실패(REJECTED) 사유. 그 외 상태에서는 null.
    @Enumerated(EnumType.STRING)
    @Column(name = "reject_reason", length = 30)
    private RejectReason rejectReason;

    private Order(UUID orderId, Long userId, Long stockId, OrderType orderType,
                  OrderSide side, Long quantity, Long price, Long limitPrice,
                  Instant expiresAt, OrderStatus status) {
        this.orderId = orderId;
        this.userId = userId;
        this.stockId = stockId;
        this.orderType = orderType;
        this.side = side;
        this.quantity = quantity;
        this.price = price;
        this.limitPrice = limitPrice;
        this.expiresAt = expiresAt;
        this.status = status;
    }

    /** 사전 검증을 통과한 시장가 주문을 접수 상태(ACCEPTED)로 생성한다. */
    public static Order accept(UUID orderId, Long userId, Long stockId,
                               OrderSide side, Long quantity, Long price) {
        return new Order(orderId, userId, stockId, OrderType.MARKET, side, quantity, price,
                null, null, OrderStatus.ACCEPTED);
    }

    /**
     * 사전 검증을 통과한 지정가 예약 주문을 대기 상태(PENDING)로 생성한다.
     * price 는 접수 시점의 시장가 스냅샷(참고용), limitPrice 는 사용자 지정가, expiresAt 는 당일 마감이다.
     */
    public static Order acceptLimit(UUID orderId, Long userId, Long stockId, OrderSide side,
                                    Long quantity, Long price, Long limitPrice, Instant expiresAt) {
        return new Order(orderId, userId, stockId, OrderType.LIMIT, side, quantity, price,
                limitPrice, expiresAt, OrderStatus.PENDING);
    }

    /**
     * 같은 orderId 재요청이 동일한 주문 내용인지 비교한다. (멱등성 판정용)
     * 내용이 다르면 ORDER_ID_CONFLICT 로 거부해야 한다.
     */
    public boolean matches(Long userId, Long stockId, OrderSide side, Long quantity) {
        return this.userId.equals(userId)
                && this.stockId.equals(stockId)
                && this.side == side
                && this.quantity.equals(quantity);
    }

    /** 체결 성공: 상태를 FILLED 로 전이한다. */
    public void markFilled() {
        this.status = OrderStatus.FILLED;
    }

    /** 체결 실패: 상태를 REJECTED 로 전이하고 사유를 기록한다. */
    public void markRejected(RejectReason reason) {
        this.status = OrderStatus.REJECTED;
        this.rejectReason = reason;
    }

    /** 사용자 취소: 상태를 CANCELLED 로 전이한다. (선점 해제는 호출부에서 함께 처리) */
    public void markCancelled() {
        this.status = OrderStatus.CANCELLED;
    }

    /** 유효기간 만료: 상태를 EXPIRED 로 전이한다. (선점 해제는 호출부에서 함께 처리) */
    public void markExpired() {
        this.status = OrderStatus.EXPIRED;
    }

    // --- Persistable ---
    // 클라이언트가 지정한 UUID 를 PK 로 쓰면 save() 의 기본 판정(id != null → 기존 엔티티)이
    // merge(SELECT 후 UPDATE/INSERT)를 타서, 동일 PK 중복이 예외 없이 조용한 UPDATE 로 덮어써질 수 있다.
    // isNew()=true 로 강제해 항상 persist(순수 INSERT)를 타게 하면, 중복은 반드시 제약 위반으로 드러난다.
    // createdAt(@CreatedDate)은 최초 persist 시점에 채워지므로 신규/영속 여부 판별에 활용한다.
    @Override
    public UUID getId() {
        return orderId;
    }

    @Override
    public boolean isNew() {
        return getCreatedAt() == null;
    }
}
