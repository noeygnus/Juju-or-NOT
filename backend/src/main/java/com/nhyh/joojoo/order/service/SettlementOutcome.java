package com.nhyh.joojoo.order.service;

import com.nhyh.joojoo.order.dto.OrderResultEvent;

/**
 * 체결 처리 결과. 트랜잭션 커밋 이후 호출부가 이 userId 에게 event 를 WebSocket 으로 발행한다.
 * (발행을 트랜잭션 밖에서 하기 위해 결과만 담아 반환한다.)
 */
public record SettlementOutcome(Long userId, OrderResultEvent event) {
}
