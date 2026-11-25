package com.nhyh.joojoo.domain.portfolio.event;

import com.nhyh.joojoo.domain.portfolio.messaging.PortfolioRealtimePublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * {@link PortfolioChangedEvent}를 받아 커밋 이후 최신 자산 현황을 실시간으로 push 한다.
 *
 * <p>AFTER_COMMIT 이므로 자산 변경(예: 게임 보상 적립)이 반영된 상태를 {@code getSummary}가 읽는다.
 * 별도 스레드(@Async)에서 실행되어 트리거 요청의 응답을 지연시키지 않으며, 발행 실패는 publisher가 격리한다.
 */
@Component
@RequiredArgsConstructor
public class PortfolioRealtimeEventListener {

    private final PortfolioRealtimePublisher portfolioRealtimePublisher;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPortfolioChanged(PortfolioChangedEvent event) {
        portfolioRealtimePublisher.publish(event.userId());
    }
}
