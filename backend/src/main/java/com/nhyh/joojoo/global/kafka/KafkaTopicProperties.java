package com.nhyh.joojoo.global.kafka;

import com.nhyh.joojoo.global.outbox.OutboxEventType;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Kafka 토픽 설정. (application.yaml 의 messaging.kafka.* 바인딩)
 *
 * <p>운영·staging 이 한 브로커를 공유하므로(postgres 를 DB 이름으로 나눈 것과 같은 방식) 토픽 이름 앞에
 * 환경 prefix 를 붙여 분리한다. 운영은 빈 값, staging 은 Jenkinsfile.stg 가 {@code stg.} 를 주입한다.
 * 분리하지 않으면 staging 이 운영 주문 메시지를 가져가 자기 DB 에서 찾지 못하고 버린다.
 *
 * @param envPrefix               토픽 이름 앞에 붙는 환경 구분자 (예: {@code stg.}). 미설정이면 빈 값
 * @param orderAcceptedPartitions 주문 접수 토픽 파티션 수. 한 번 늘리면 줄일 수 없으므로 작게 시작한다
 * @param orderFilledPartitions   체결 완료 토픽 파티션 수
 */
@ConfigurationProperties(prefix = "messaging.kafka")
public record KafkaTopicProperties(
        String envPrefix,
        int orderAcceptedPartitions,
        int orderFilledPartitions
) {

    private static final String ORDER_ACCEPTED = "order.accepted";
    private static final String ORDER_FILLED = "order.filled";
    /** 처리 실패 메시지를 모아 두는 반송함(Dead Letter Topic) 접미사. 원본 토픽 이름 뒤에 붙는다. */
    private static final String DLT_SUFFIX = ".DLT";

    public KafkaTopicProperties {
        envPrefix = envPrefix == null ? "" : envPrefix;
    }

    /** 접수된 주문의 체결 요청 토픽. 키는 userId(같은 사용자 주문을 한 파티션에 모아 지갑 경합을 줄인다). */
    public String orderAccepted() {
        return envPrefix + ORDER_ACCEPTED;
    }

    /**
     * 체결 완료 토픽. 키는 stockId(같은 종목 체결을 한 파티션에 모아, 가격 임팩트가 체결 순서대로 반영되게 한다).
     * 시장가·지정가 체결 모두 여기로 온다.
     */
    public String orderFilled() {
        return envPrefix + ORDER_FILLED;
    }

    /**
     * 원본 토픽의 반송함(DLT) 이름. 재시도를 다 써도 처리하지 못했거나 재시도가 무의미한 메시지를 버리지 않고 옮겨 둔다.
     * 원본에 이미 환경 prefix 가 붙어 있으므로 여기선 접미사만 붙인다 (stg.order.accepted → stg.order.accepted.DLT).
     */
    public static String dltOf(String topic) {
        return topic + DLT_SUFFIX;
    }

    /**
     * 컨슈머 그룹 이름. 토픽과 같은 환경 prefix 를 붙여, 운영·staging 컨슈머가 한 그룹으로 묶여 서로의
     * 파티션을 나눠 갖지 않게 한다(오프셋도 환경별로 따로 관리된다).
     */
    public String consumerGroup(String name) {
        return envPrefix + name;
    }

    /**
     * Outbox 이벤트 타입이 발행될 토픽. relay 가 이 매핑으로 토픽을 고른다.
     * 타입이 추가되면 switch 가 컴파일 에러로 알려 주므로 매핑 누락이 런타임까지 가지 않는다.
     */
    public String topicFor(OutboxEventType type) {
        return switch (type) {
            case ORDER_ACCEPTED -> orderAccepted();
            case ORDER_FILLED -> orderFilled();
        };
    }
}
