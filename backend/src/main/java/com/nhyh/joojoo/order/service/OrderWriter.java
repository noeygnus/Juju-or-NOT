package com.nhyh.joojoo.order.service;

import com.nhyh.joojoo.global.outbox.OutboxEvent;
import com.nhyh.joojoo.global.outbox.OutboxEventRepository;
import com.nhyh.joojoo.global.outbox.OutboxEventType;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 주문 INSERT 를 <b>독립 트랜잭션</b>에서 수행한다.
 *
 * <p>PK 충돌로 flush 가 실패하면 해당 트랜잭션은 abort(오염) 상태가 되어, 그 안에서는 ROLLBACK 외
 * 어떤 쿼리도 실행할 수 없다. 삽입을 REQUIRES_NEW 로 분리하면 실패 시 이 트랜잭션만 롤백·종료되고,
 * 호출부(OrderService)는 오염되지 않은 새 커넥션에서 멱등 재조회를 이어갈 수 있다.
 *
 * <p><b>Outbox</b>: 체결 요청 메시지(ORDER_ACCEPTED)를 주문과 <b>같은 트랜잭션</b>에서 outbox 에 기록한다.
 * 주문이 커밋되면 메시지도 반드시 남고, 롤백되면 함께 사라진다(이중 쓰기 유실 방지). 이후 OutboxRelay 가
 * Kafka(order.accepted)로 발행하고, OrderSettlementConsumer 가 받아 체결한다.
 */
@Component
@RequiredArgsConstructor
public class OrderWriter {

    private final OrderRepository orderRepository;
    private final OutboxEventRepository outboxEventRepository;

    /**
     * 주문을 저장하고 즉시 flush 한다. 중복 PK 면 {@code DataIntegrityViolationException} 을 던지고,
     * 이 경우 outbox 도 기록되지 않는다(멱등 재요청이 메시지를 중복 생성하지 않음).
     * 저장이 성공하면 체결 요청을 outbox 에 기록한다.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insert(Order order) {
        orderRepository.saveAndFlush(order);
        // key=userId: 같은 사용자의 주문을 한 파티션에 모아 체결 시 지갑 경합을 줄인다. payload 는 주문 ID 만 싣는다.
        outboxEventRepository.save(OutboxEvent.of(OutboxEventType.ORDER_ACCEPTED,
                String.valueOf(order.getUserId()), order.getOrderId().toString()));
    }
}
