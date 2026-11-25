package com.nhyh.joojoo.order.messaging;

import com.nhyh.joojoo.global.outbox.OutboxEvent;
import com.nhyh.joojoo.global.outbox.OutboxEventRepository;
import com.nhyh.joojoo.global.outbox.OutboxEventType;
import com.nhyh.joojoo.order.entity.Order;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * 체결 완료(ORDER_FILLED)를 outbox 에 기록한다. 호출부(체결) 트랜잭션 안에서 불려야 체결과 원자적으로 남는다.
 *
 * <p>체결이 커밋되면 메시지도 반드시 남고, 체결이 롤백되면 함께 사라진다. 그래서 "체결됐는데 가격에 반영 안 됨"
 * 이나 "체결 안 됐는데 가격만 움직임" 이 생기지 않는다. key=stockId 로 같은 종목 체결을 한 파티션에 모은다.
 */
@Component
@RequiredArgsConstructor
public class OrderFilledOutboxWriter {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public void record(Order order, long executedPrice, Instant executedAt) {
        OrderFilledMessage message = new OrderFilledMessage(order.getOrderId(), order.getStockId(),
                order.getSide(), order.getQuantity(), executedPrice, executedAt);
        outboxEventRepository.save(OutboxEvent.of(OutboxEventType.ORDER_FILLED,
                String.valueOf(order.getStockId()), serialize(message)));
    }

    private String serialize(OrderFilledMessage message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (JacksonException e) {
            // 단순 record 라 사실상 도달 불가. 던지면 체결 트랜잭션이 롤백되어 "기록 없는 체결" 이 남지 않는다.
            throw new IllegalStateException("체결 메시지 직렬화 실패: orderId=" + message.orderId(), e);
        }
    }
}
