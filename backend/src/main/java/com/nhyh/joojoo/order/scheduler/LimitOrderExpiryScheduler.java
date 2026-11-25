package com.nhyh.joojoo.order.scheduler;

import com.nhyh.joojoo.domain.portfolio.messaging.PortfolioRealtimePublisher;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.order.service.LimitOrderLifecycleService;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 유효기간(당일 마감)이 지난 미체결 예약(PENDING)을 만료 처리하는 sweeper.
 *
 * <p>매칭 스케줄러와 달리 <b>{@code isOpen()} 가드를 두지 않는다</b>: 예약의 유효기간은 당일 마감(일반 장 18:00, 24시간 장 다음날 09:00)이라
 * 만료 대상은 폐장 이후에 생기기 때문이다(장중에는 expires_at 이 미래라 조회 결과가 비어 무해). 시세 엔진과
 * 동일하게 {@code game.engine.enabled} + 리더 1대에서만 돌아 중복 만료를 막는다.
 *
 * <p>주문별로 독립 트랜잭션({@link LimitOrderLifecycleService#expire})에서 처리해, 한 건 실패가 나머지를
 * 막지 않게 한다. 만료로 선점이 풀려 가용값이 바뀌므로 해당 사용자에게 자산 현황을 push 한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "game.engine", name = "enabled", havingValue = "true")
public class LimitOrderExpiryScheduler {

    private final OrderRepository orderRepository;
    private final LimitOrderLifecycleService limitOrderLifecycleService;
    private final GameClock gameClock;
    private final EngineLeadership leadership;
    private final PortfolioRealtimePublisher portfolioRealtimePublisher;

    @Scheduled(fixedDelayString = "${order.expiry.sweep-interval-ms:60000}")
    void expireDue() {
        if (!leadership.isLeader()) {
            return;   // 리더 1대만 만료 처리(다중 인스턴스 중복 방지). 폐장 여부는 보지 않는다.
        }
        Instant now = gameClock.now().toInstant();
        List<Order> due = orderRepository.findByStatusAndExpiresAtLessThanEqual(OrderStatus.PENDING, now);
        for (Order order : due) {
            try {
                Long userId = limitOrderLifecycleService.expire(order.getOrderId());
                if (userId != null) {
                    portfolioRealtimePublisher.publish(userId);
                }
            } catch (Exception e) {
                log.error("Limit order expiry failed: orderId={}", order.getOrderId(), e);
            }
        }
    }
}
