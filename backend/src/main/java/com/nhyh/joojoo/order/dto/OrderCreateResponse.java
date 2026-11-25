package com.nhyh.joojoo.order.dto;

import com.nhyh.joojoo.order.entity.Order;

/**
 * 주문 접수 응답. status 는 접수 시점의 주문 상태(ACCEPTED)이며, 체결 완료를 의미하지 않는다.
 * 실제 체결 결과(FILLED/REJECTED)는 이후 WebSocket 으로 비동기 전달된다.
 */
public record OrderCreateResponse(
        String orderId,
        String status
) {
    public static OrderCreateResponse from(Order order) {
        return new OrderCreateResponse(order.getOrderId().toString(), order.getStatus().name());
    }
}
