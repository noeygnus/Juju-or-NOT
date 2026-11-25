package com.nhyh.joojoo.order.entity;

import com.nhyh.joojoo.global.entity.CreatedOnlyBaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * 체결 내역. 주문(order_id)이 실제로 체결될 때 기록되는 append-only 엔티티.
 * price 는 실제 체결가, tradedAt 은 실제 체결 시각이다.
 */
@Entity
@Table(name = "trades")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trade extends CreatedOnlyBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "trade_id")
    private Long id;

    @Column(name = "order_id", nullable = false, columnDefinition = "uuid")
    private UUID orderId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Enumerated(EnumType.STRING)
    @Column(name = "trade_type", nullable = false, length = 4)
    private OrderSide side;

    @Column(name = "quantity", nullable = false)
    private Long quantity;

    @Column(name = "price", nullable = false)
    private Long price;

    @Column(name = "traded_at", nullable = false)
    private Instant tradedAt;

    private Trade(UUID orderId, Long userId, Long stockId,
                  OrderSide side, Long quantity, Long price, Instant tradedAt) {
        this.orderId = orderId;
        this.userId = userId;
        this.stockId = stockId;
        this.side = side;
        this.quantity = quantity;
        this.price = price;
        this.tradedAt = tradedAt;
    }

    /** 체결 성공 시점의 체결 내역을 기록한다. */
    public static Trade of(UUID orderId, Long userId, Long stockId,
                           OrderSide side, long quantity, long price, Instant tradedAt) {
        return new Trade(orderId, userId, stockId, side, quantity, price, tradedAt);
    }
}
