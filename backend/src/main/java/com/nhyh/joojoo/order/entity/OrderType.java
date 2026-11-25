package com.nhyh.joojoo.order.entity;

/**
 * 주문 유형.
 * - MARKET: 시장가. 접수 즉시 현재가로 체결한다(기존 동작).
 * - LIMIT: 지정가 예약. 사용자가 지정한 가격(limitPrice)에 도달할 때까지 PENDING 으로 대기하다,
 *          매칭 조건(매수 현재가≤지정가 / 매도 현재가≥지정가)을 만족하면 그 순간의 현재가로 체결한다.
 */
public enum OrderType {
    MARKET,
    LIMIT
}
