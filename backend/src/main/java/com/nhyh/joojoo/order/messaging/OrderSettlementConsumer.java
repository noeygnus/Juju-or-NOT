package com.nhyh.joojoo.order.messaging;

import com.nhyh.joojoo.domain.portfolio.messaging.PortfolioRealtimePublisher;
import com.nhyh.joojoo.global.kafka.KafkaTopicProperties;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.service.OrderSettlementService;
import com.nhyh.joojoo.order.service.SettlementOutcome;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * {@code order.accepted} 를 구독해 접수된 시장가 주문을 체결하고 결과를 사용자에게 발행한다.
 *
 * <p><b>전달 보장</b>: 오프셋은 이 메서드가 정상 반환된 뒤 커밋된다. 체결 중 예외가 나면 오프셋이 커밋되지 않아
 * 같은 메시지를 다시 받는다(at-least-once). relay 재발행이나 재시도로 같은 주문이 두 번 와도
 * {@link OrderSettlementService#settle}이 주문 행 락 + 상태 가드로 한 번만 체결하고, 두 번째는 null 이다.
 *
 * <p><b>발행 분리</b>: 체결(DB)과 결과 push(WebSocket)를 나눈다. settle 은 이미 커밋된 뒤라, push 실패를 밖으로
 * 던지면 메시지가 재처리되어도 settle 이 null 을 돌려줘 결과를 다시 보내지 못한다. 그래서 push 실패는 로깅만 한다.
 *
 * <p>토픽·그룹 이름은 환경 prefix 규칙({@link KafkaTopicProperties})을 따르도록 {@code __listener}(이 빈)의
 * 메서드에서 가져온다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderSettlementConsumer {

    private static final String GROUP = "order-settlement";

    private final OrderSettlementService orderSettlementService;
    private final OrderResultPublisher orderResultPublisher;
    private final PortfolioRealtimePublisher portfolioRealtimePublisher;
    private final KafkaTopicProperties topics;

    /** 메시지 key=userId(파티션 결정용), value=orderId. 체결에는 orderId 만 쓴다. */
    @KafkaListener(topics = "#{__listener.topic()}", groupId = "#{__listener.groupId()}")
    public void onOrderAccepted(String orderId) {
        SettlementOutcome outcome = orderSettlementService.settle(UUID.fromString(orderId));
        if (outcome == null) {
            return;   // 이미 체결·거절됐거나 없는 주문(중복 메시지) → 할 일 없음
        }
        publishResult(outcome);
    }

    private void publishResult(SettlementOutcome outcome) {
        try {
            orderResultPublisher.publish(outcome.userId(), outcome.event());
            // 체결(FILLED)로 잔액·보유가 바뀐 경우에만 최신 자산 현황을 push 한다. (REJECTED 는 자산 변화 없음)
            if (outcome.event().status() == OrderStatus.FILLED) {
                portfolioRealtimePublisher.publish(outcome.userId());
            }
        } catch (Exception e) {
            log.error("Order result push failed: orderId={}, userId={}",
                    outcome.event().orderId(), outcome.userId(), e);
        }
    }

    public String topic() {
        return topics.orderAccepted();
    }

    public String groupId() {
        return topics.consumerGroup(GROUP);
    }
}
