package com.nhyh.joojoo.order.scheduler;

import com.nhyh.joojoo.domain.portfolio.messaging.PortfolioRealtimePublisher;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.messaging.OrderResultPublisher;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.order.service.OrderSettlementService;
import com.nhyh.joojoo.order.service.SettlementOutcome;
import com.nhyh.joojoo.stock.service.GameQuote;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 지정가 예약(PENDING) 주문의 체결 매칭. 매 초 대기 주문을 훑어 crossing(매수 현재가≤지정가 /
 * 매도 현재가≥지정가)을 만족하는 주문을 체결시킨다.
 *
 * <p><b>단일 발행자 보장</b>: 시세 엔진과 동일하게 {@code game.engine.enabled=true} 인스턴스에서만 동작하고,
 * 그중 리더 1대만 실제로 매칭한다({@link EngineLeadership}). Blue-Green 무중단 배포로 신·구 컨테이너가
 * 잠깐 겹쳐도 매칭 주체는 항상 1대다. 폐장 중에는 시세가 없으므로 돌지 않는다.
 *
 * <p>여기서는 현재가로 crossing 을 <b>사전 필터</b>만 하고, 실제 체결(잔액/보유 반영·상태 전이)은
 * {@link OrderSettlementService#settle}에 위임한다. settle 이 트랜잭션 안에서 crossing 을 재확인하고
 * 상태 가드(PENDING→FILLED)로 중복 체결을 막으므로, 사전 필터가 조금 낙관적이어도 안전하다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "game.engine", name = "enabled", havingValue = "true")
public class LimitOrderMatcher {

    private final OrderRepository orderRepository;
    private final OrderSettlementService orderSettlementService;
    private final GameQuoteService gameQuoteService;
    private final GameClock gameClock;
    private final EngineLeadership leadership;
    private final OrderResultPublisher orderResultPublisher;
    private final PortfolioRealtimePublisher portfolioRealtimePublisher;

    @Scheduled(fixedDelay = 1000)
    void match() {
        if (!leadership.isLeader() || !gameClock.isOpen()) {
            return;   // 리더가 아니거나 폐장 중이면 매칭하지 않는다.
        }
        List<Order> pending = orderRepository.findByStatus(OrderStatus.PENDING);
        if (pending.isEmpty()) {
            return;
        }

        // 같은 종목 여러 건이 있어도 현재가는 종목당 1회만 읽는다(이번 틱 한정 캐시).
        Map<Long, Long> priceByStock = new HashMap<>();
        Instant now = gameClock.now().toInstant();
        for (Order order : pending) {
            // 24시간 장은 마감(다음날 09:00) 직후 곧바로 다음 장이 이어져, 만료 sweeper 가 돌기 전의
            // 지난 거래일 예약이 새 장에서 체결될 수 있다 → 유효기간이 지난 예약은 건너뛴다(sweeper 가 만료 처리).
            if (order.getExpiresAt() != null && !now.isBefore(order.getExpiresAt())) {
                continue;
            }
            Long price = priceByStock.computeIfAbsent(order.getStockId(), this::currentPriceOrNull);
            if (price == null || !crossed(order, price)) {
                continue;
            }
            settleAndPublish(order.getOrderId());
        }
    }

    /** crossing 사전 필터: 매수는 현재가 ≤ 지정가, 매도는 현재가 ≥ 지정가일 때 체결 후보. */
    private boolean crossed(Order order, long price) {
        long limit = order.getLimitPrice();
        return order.getSide() == OrderSide.BUY ? price <= limit : price >= limit;
    }

    private Long currentPriceOrNull(Long stockId) {
        return gameQuoteService.currentQuote(stockId).map(GameQuote::currentPrice).orElse(null);
    }

    /**
     * 한 주문을 체결하고 결과를 발행한다. 체결 트랜잭션이 커밋된 뒤 발행하므로 발행 실패가 체결을 되돌리지
     * 않는다. 한 주문의 실패가 나머지 주문 매칭을 막지 않도록 예외는 로깅 후 격리한다.
     */
    private void settleAndPublish(UUID orderId) {
        try {
            SettlementOutcome outcome = orderSettlementService.settle(orderId);
            if (outcome == null) {
                return;   // crossing 이 되돌아갔거나 이미 처리됨 → 다음 틱 재평가
            }
            orderResultPublisher.publish(outcome.userId(), outcome.event());
            if (outcome.event().status() == OrderStatus.FILLED) {
                portfolioRealtimePublisher.publish(outcome.userId());
            }
        } catch (Exception e) {
            log.error("Limit order matching failed: orderId={}", orderId, e);
        }
    }
}
