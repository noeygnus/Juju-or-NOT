package com.nhyh.joojoo.stock.impact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.kafka.KafkaTopicProperties;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.messaging.OrderFilledMessage;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class PriceImpactConsumerTest {

    private static final Instant NOW = Instant.parse("2026-09-25T01:00:00Z");
    private static final long STOCK_ID = 1L;

    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private PriceImpactState state;
    private PriceImpactConsumer consumer;

    @BeforeEach
    void setUp() {
        state = new PriceImpactState(new PriceImpactProperties(0.0005, 0.05, 0.98));
        GameClock gameClock = mock(GameClock.class);
        given(gameClock.now()).willReturn(NOW.atZone(ZoneId.of("Asia/Seoul")));
        consumer = new PriceImpactConsumer(state, objectMapper, gameClock, new KafkaTopicProperties("stg.", 3, 3));
    }

    /** 생산자(OrderFilledOutboxWriter)와 같은 방식으로 직렬화한 메시지. */
    private String message(OrderSide side, long quantity, Instant executedAt) {
        return objectMapper.writeValueAsString(
                new OrderFilledMessage(UUID.randomUUID(), STOCK_ID, side, quantity, 10_000L, executedAt));
    }

    @Test
    @DisplayName("체결 메시지를 읽어 종목 순매수량에 쌓는다 → 다음 틱 가격에 반영")
    void 매수_체결_누적() {
        consumer.onOrderFilled(message(OrderSide.BUY, 30, NOW));
        consumer.onOrderFilled(message(OrderSide.SELL, 10, NOW));

        assertThat(state.applyTick(STOCK_ID, 10_000L)).isEqualTo(10_100L);   // 순매수 20주 → +1%
    }

    @Test
    @DisplayName("2분보다 오래된 체결은 반영하지 않는다(리더 공백 뒤 밀린 체결이 지금 가격을 튀게 하지 않도록)")
    void 오래된_체결_무시() {
        consumer.onOrderFilled(message(OrderSide.BUY, 1_000, NOW.minus(PriceImpactConsumer.STALE_AFTER).minusSeconds(1)));

        assertThat(state.applyTick(STOCK_ID, 10_000L)).isEqualTo(10_000L);
    }

    @Test
    @DisplayName("2분 이내 체결은 조금 늦게 와도 반영한다")
    void 최근_체결_반영() {
        consumer.onOrderFilled(message(OrderSide.BUY, 20, NOW.minusSeconds(90)));

        assertThat(state.applyTick(STOCK_ID, 10_000L)).isEqualTo(10_100L);
    }

    @Test
    @DisplayName("형식이 깨진 메시지는 예외 없이 건너뛴다(재시도해도 같은 결과)")
    void 깨진_메시지_건너뜀() {
        assertThatCode(() -> consumer.onOrderFilled("not-json")).doesNotThrowAnyException();
        assertThat(state.applyTick(STOCK_ID, 10_000L)).isEqualTo(10_000L);
    }

    @Test
    @DisplayName("토픽·컨슈머 그룹은 환경 prefix 를 따른다")
    void 토픽_그룹() {
        assertThat(consumer.topic()).isEqualTo("stg.order.filled");
        assertThat(consumer.groupId()).isEqualTo("stg.price-impact");
    }
}
