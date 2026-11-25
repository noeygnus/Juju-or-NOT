package com.nhyh.joojoo.order.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.entity.RejectReason;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 주문 체결 결과 이벤트. WebSocket {@code /user/queue/orders} 로 개인에게 전달된다.
 *
 * <p>FILLED 이면 {@code executedPrice}/{@code executedAt} 가, REJECTED 이면 {@code reason} 이 채워진다.
 * 나머지 필드는 null 이며 {@link JsonInclude} 로 직렬화에서 제외한다. (userId 는 destination 라우팅으로
 * 구분하므로 페이로드에 포함하지 않는다.)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OrderResultEvent(
        UUID orderId,
        Long stockId,
        OrderSide side,
        long quantity,
        OrderStatus status,
        Long executedPrice,
        OffsetDateTime executedAt,
        RejectReason reason
) {

    /** 체결 성공 이벤트. */
    public static OrderResultEvent filled(
            UUID orderId, Long stockId, OrderSide side, long quantity,
            long executedPrice, OffsetDateTime executedAt) {
        return new OrderResultEvent(
                orderId, stockId, side, quantity, OrderStatus.FILLED,
                executedPrice, executedAt, null);
    }

    /** 체결 실패 이벤트. */
    public static OrderResultEvent rejected(
            UUID orderId, Long stockId, OrderSide side, long quantity, RejectReason reason) {
        return new OrderResultEvent(
                orderId, stockId, side, quantity, OrderStatus.REJECTED,
                null, null, reason);
    }
}
