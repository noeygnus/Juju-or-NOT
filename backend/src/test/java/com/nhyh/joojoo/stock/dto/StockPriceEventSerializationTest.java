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
 * StockPriceEvent 의 전송 JSON 계약을 검증한다.
 *
 * <p>Boot 4 STOMP 기본 컨버터(Jackson 3 기반 JacksonJsonMessageConverter)로 직렬화하여,
 * 스펙 필드 구성과 OffsetDateTime(+09:00) 포맷, 등락률 소수 표현이 명세와 일치하는지 확인한다.
 */
class StockPriceEventSerializationTest {

    private final MessageConverter converter = new JacksonJsonMessageConverter();

    private String toJson(StockPriceEvent event) {
        Message<?> message = converter.toMessage(event, null);
        assertThat(message).isNotNull();
        return new String((byte[]) message.getPayload(), StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("스펙 필드(stockId·currentPrice·changeRate·volume·asOf)를 명세 포맷으로 직렬화한다")
    void 직렬화_계약() {
        StockPriceEvent event = new StockPriceEvent(
                1L, 82_200L, new BigDecimal("1.36"), 15_382_100L,
                OffsetDateTime.parse("2026-09-03T14:32:01+09:00"));

        String json = toJson(event);

        assertThat(json).as("json=%s", json)
                .contains("\"stockId\":1")
                .contains("\"currentPrice\":82200")
                .contains("\"changeRate\":1.36")
                .contains("\"volume\":15382100")
                .contains("\"asOf\":\"2026-09-03T14:32:01+09:00\"");
    }

    @Test
    @DisplayName("음수 등락률도 부호를 유지한 소수로 직렬화한다")
    void 음수_등락률_직렬화() {
        StockPriceEvent event = new StockPriceEvent(
                2L, 188_700L, new BigDecimal("-0.54"), 8_942_000L,
                OffsetDateTime.parse("2026-09-03T14:32:02+09:00"));

        String json = toJson(event);

        assertThat(json).as("json=%s", json).contains("\"changeRate\":-0.54");
    }
}
