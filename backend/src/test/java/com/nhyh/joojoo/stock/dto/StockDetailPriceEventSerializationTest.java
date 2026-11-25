package com.nhyh.joojoo.stock.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.converter.MessageConverter;

/**
 * StockDetailPriceEvent 의 전송 JSON 계약을 검증한다.
 *
 * <p>Boot 4 STOMP 기본 컨버터(Jackson 3)로 직렬화하여, 스펙 필드 구성(changeAmount·highPrice·lowPrice 포함,
 * openPrice 미포함)과 OffsetDateTime(+09:00) 포맷이 명세와 일치하는지 확인한다.
 */
class StockDetailPriceEventSerializationTest {

    private final MessageConverter converter = new JacksonJsonMessageConverter();

    private String toJson(StockDetailPriceEvent event) {
        Message<?> message = converter.toMessage(event, null);
        assertThat(message).isNotNull();
        return new String((byte[]) message.getPayload(), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("스펙 필드를 명세 포맷으로 직렬화하고 openPrice는 포함하지 않는다")
    void 직렬화_계약() {
        StockDetailPriceEvent event = new StockDetailPriceEvent(
                1L, 82_200L, 1_100L, new BigDecimal("1.36"), 82_500L, 80_900L, 15_382_100L,
                OffsetDateTime.parse("2026-09-03T14:32:00+09:00"));

        String json = toJson(event);

        assertThat(json).as("json=%s", json)
                .contains("\"stockId\":1")
                .contains("\"currentPrice\":82200")
                .contains("\"changeAmount\":1100")
                .contains("\"changeRate\":1.36")
                .contains("\"highPrice\":82500")
                .contains("\"lowPrice\":80900")
                .contains("\"volume\":15382100")
                .contains("\"asOf\":\"2026-09-03T14:32:00+09:00\"")
                .doesNotContain("openPrice");
    }

    @Test
    @DisplayName("하락 시 changeAmount·changeRate 가 음수 부호를 유지한다")
    void 하락_직렬화() {
        StockDetailPriceEvent event = new StockDetailPriceEvent(
                2L, 188_700L, -1_000L, new BigDecimal("-0.53"), 190_000L, 187_500L, 8_942_000L,
                OffsetDateTime.parse("2026-09-03T14:32:02+09:00"));

        String json = toJson(event);

        assertThat(json).as("json=%s", json)
                .contains("\"changeAmount\":-1000")
                .contains("\"changeRate\":-0.53");
    }
}
