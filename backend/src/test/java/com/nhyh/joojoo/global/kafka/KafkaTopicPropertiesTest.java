package com.nhyh.joojoo.global.kafka;

import static org.assertj.core.api.Assertions.assertThat;

import com.nhyh.joojoo.global.outbox.OutboxEventType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KafkaTopicPropertiesTest {

    @Test
    @DisplayName("운영은 prefix 없이 기본 토픽 이름을 쓴다")
    void 운영_prefix_없음() {
        assertThat(new KafkaTopicProperties("", 3, 3).orderAccepted()).isEqualTo("order.accepted");
    }

    @Test
    @DisplayName("prefix 가 설정되지 않아(null) 도 기본 토픽 이름을 쓴다")
    void prefix_미설정() {
        assertThat(new KafkaTopicProperties(null, 3, 3).orderAccepted()).isEqualTo("order.accepted");
    }

    @Test
    @DisplayName("staging 은 prefix 를 붙여 운영 토픽과 분리한다")
    void staging_prefix() {
        assertThat(new KafkaTopicProperties("stg.", 3, 3).orderAccepted()).isEqualTo("stg.order.accepted");
    }

    @Test
    @DisplayName("컨슈머 그룹도 토픽과 같은 환경 prefix 로 분리한다")
    void 컨슈머_그룹_prefix() {
        assertThat(new KafkaTopicProperties("", 3, 3).consumerGroup("order-settlement")).isEqualTo("order-settlement");
        assertThat(new KafkaTopicProperties("stg.", 3, 3).consumerGroup("order-settlement"))
                .isEqualTo("stg.order-settlement");
    }

    @Test
    @DisplayName("Outbox 이벤트 타입은 환경 prefix 가 붙은 해당 토픽으로 매핑된다")
    void 이벤트_타입_토픽_매핑() {
        assertThat(new KafkaTopicProperties("", 3, 3).topicFor(OutboxEventType.ORDER_ACCEPTED))
                .isEqualTo("order.accepted");
        assertThat(new KafkaTopicProperties("stg.", 3, 3).topicFor(OutboxEventType.ORDER_ACCEPTED))
                .isEqualTo("stg.order.accepted");
    }

    @Test
    @DisplayName("체결 완료 이벤트는 환경 prefix 가 붙은 order.filled 토픽으로 매핑된다")
    void 체결_완료_토픽_매핑() {
        assertThat(new KafkaTopicProperties("", 3, 3).topicFor(OutboxEventType.ORDER_FILLED))
                .isEqualTo("order.filled");
        assertThat(new KafkaTopicProperties("stg.", 3, 3).topicFor(OutboxEventType.ORDER_FILLED))
                .isEqualTo("stg.order.filled");
    }

    @Test
    @DisplayName("반송함(DLT)은 환경 prefix 가 붙은 원본 토픽 뒤에 .DLT 를 붙인다")
    void 반송함_이름() {
        assertThat(KafkaTopicProperties.dltOf(new KafkaTopicProperties("", 3, 3).orderAccepted()))
                .isEqualTo("order.accepted.DLT");
        assertThat(KafkaTopicProperties.dltOf(new KafkaTopicProperties("stg.", 3, 3).orderFilled()))
                .isEqualTo("stg.order.filled.DLT");
    }
}
