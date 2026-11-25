package com.nhyh.joojoo.order.entity;

/**
 * 주문 상태.
 * - ACCEPTED: 시장가 접수 완료(사전 검증 통과). 아직 체결 전.
 * - PENDING: 지정가 예약 접수 완료. 가격이 도달할 때까지 대기(자금·수량은 선점된 상태).
 * - FILLED: 체결 완료.
 * - REJECTED: 체결 실패(최종 검증 실패 등).
 * - CANCELLED: 사용자가 예약을 취소함(선점 해제).
 * - EXPIRED: 유효기간(당일 마감)까지 미체결되어 만료됨(선점 해제).
 */
public enum OrderStatus {
    ACCEPTED,
    PENDING,
    FILLED,
    REJECTED,
    CANCELLED,
    EXPIRED
}
