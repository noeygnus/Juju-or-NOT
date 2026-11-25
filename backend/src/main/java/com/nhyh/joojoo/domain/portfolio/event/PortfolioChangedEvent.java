package com.nhyh.joojoo.domain.portfolio.event;

/**
 * 사용자의 자산에 영향을 주는 변경이 커밋되었음을 알리는 도메인 이벤트.
 * 트랜잭션 안에서 발행하면 {@code @TransactionalEventListener(AFTER_COMMIT)}가 커밋 이후
 * 최신 자산 현황을 실시간으로 push 한다(게임 보상 등 요청 트랜잭션 경로에서 사용).
 */
public record PortfolioChangedEvent(Long userId) {
}
