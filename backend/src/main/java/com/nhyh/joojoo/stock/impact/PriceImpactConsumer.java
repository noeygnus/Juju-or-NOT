package com.nhyh.joojoo.stock.impact;

import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.kafka.KafkaTopicProperties;
import com.nhyh.joojoo.order.messaging.OrderFilledMessage;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * {@code order.filled} 를 구독해 체결 순매수량을 {@link PriceImpactState}에 쌓는다. 시세 엔진이 매 틱 이 값을 꺼내 가격에 반영한다.
 *
 * <p><b>리더 전용</b>: 임팩트 상태는 시세 엔진이 도는 리더 인스턴스 메모리에만 있다. 다른 인스턴스가 메시지를 가져가면
 * 그 메모리에 쌓여 가격에 반영되지 않으므로, 자동 시작을 끄고({@code autoStartup=false})
 * {@link PriceImpactConsumerLeadership}이 리더일 때만 켠다. 리더가 바뀌면 새 리더가 커밋된 오프셋부터 이어 읽는다.
 *
 * <p><b>오래된 체결은 버린다</b>: 리더 공백(배포·장애)으로 밀려 있던 체결을 한꺼번에 받으면, 이미 감쇠로 사라졌어야 할
 * 과거 매수세가 지금 가격을 튀게 한다. 임팩트는 약 2분이면 거의 0 이 되므로 그보다 오래된 체결은 반영하지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "game.engine", name = "enabled", havingValue = "true")
public class PriceImpactConsumer {

    /** 리더십 동기화가 컨테이너를 찾는 이름. */
    public static final String LISTENER_ID = "price-impact";

    private static final String GROUP = "price-impact";
    /** 이보다 오래된 체결은 반영해도 감쇠로 거의 0 이라 버린다(0.98^120 ≈ 9%). */
    static final Duration STALE_AFTER = Duration.ofMinutes(2);

    private final PriceImpactState priceImpactState;
    private final ObjectMapper objectMapper;
    private final GameClock gameClock;
    private final KafkaTopicProperties topics;

    /** 메시지 key=stockId, value=OrderFilledMessage JSON. 리더 1대가 순서대로 쌓기만 하므로 스레드 1개면 충분하다. */
    @KafkaListener(id = LISTENER_ID, topics = "#{__listener.topic()}", groupId = "#{__listener.groupId()}",
            autoStartup = "false", concurrency = "1")
    public void onOrderFilled(String payload) {
        OrderFilledMessage fill;
        try {
            fill = objectMapper.readValue(payload, OrderFilledMessage.class);
        } catch (JacksonException e) {
            // 형식이 깨진 메시지는 다시 받아도 똑같이 깨져 있다. 재시도 없이 건너뛴다(가격 임팩트는 부가 효과).
            log.error("Unreadable order.filled message, skipped: payload={}", payload, e);
            return;
        }
        Instant now = gameClock.now().toInstant();
        if (fill.executedAt().isBefore(now.minus(STALE_AFTER))) {
            log.debug("Stale fill ignored for price impact: orderId={}, executedAt={}", fill.orderId(), fill.executedAt());
            return;
        }
        priceImpactState.recordFill(fill.stockId(), fill.side(), fill.quantity());
    }

    public String topic() {
        return topics.orderFilled();
    }

    public String groupId() {
        return topics.consumerGroup(GROUP);
    }
}
