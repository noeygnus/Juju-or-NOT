package com.nhyh.joojoo.order.dto;

import com.nhyh.joojoo.order.entity.Order;
import java.time.Instant;

/**
 * 미체결 예약(PENDING) 주문 조회 응답 한 건. 예약 목록 화면에서 사용한다.
 * limitPrice(지정가)·expiresAt(당일 마감)로 "얼마에·언제까지" 걸어둔 예약인지 보여 준다.
 */
public record PendingOrderResponse(
        String orderId,
        Long stockId,
        String side,
        String orderType,
        Long quantity,
        Long limitPrice,
        Instant expiresAt,
        Instant createdAt
) {
    public static PendingOrderResponse from(Order order) {
        return new PendingOrderResponse(
                order.getOrderId().toString(),
                order.getStockId(),
                order.getSide().name(),
                order.getOrderType().name(),
                order.getQuantity(),
                order.getLimitPrice(),
                order.getExpiresAt(),
                order.getCreatedAt());
    }
}
