package com.nhyh.joojoo.global.outbox;

/** Outbox 에 기록되는 메시지 종류. relay 가 이 값으로 발행할 토픽을 고른다. */
public enum OutboxEventType {

    /** 주문 접수(ACCEPTED) → 체결 요청. key=userId, payload=orderId. */
    ORDER_ACCEPTED,

    /** 주문 체결 완료(FILLED) → 가격 임팩트 등. key=stockId, payload=체결 내역 JSON(OrderFilledMessage). */
    ORDER_FILLED
}
