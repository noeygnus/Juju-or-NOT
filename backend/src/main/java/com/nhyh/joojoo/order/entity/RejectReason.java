package com.nhyh.joojoo.order.entity;

/**
 * 주문 체결 실패(REJECTED) 사유. 체결 처리 시점의 상태 변화로 인해 발생한다.
 * - INSUFFICIENT_BALANCE: 체결 시점에 매수 가능한 잔액이 부족함
 * - INSUFFICIENT_HOLDING: 체결 시점에 매도 가능한 보유 수량이 부족함
 * - MARKET_DATA_UNAVAILABLE: 체결에 필요한 현재가를 조회할 수 없음
 */
public enum RejectReason {
    INSUFFICIENT_BALANCE,
    INSUFFICIENT_HOLDING,
    MARKET_DATA_UNAVAILABLE
}
