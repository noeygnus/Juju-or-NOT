package com.nhyh.joojoo.order.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.portfolio.messaging.PortfolioRealtimePublisher;
import com.nhyh.joojoo.global.kafka.KafkaTopicProperties;
import com.nhyh.joojoo.order.dto.OrderResultEvent;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.RejectReason;
import com.nhyh.joojoo.order.service.OrderSettlementService;
import com.nhyh.joojoo.order.service.SettlementOutcome;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;

class OrderSettlementConsumerTest {

    private static final Long USER_ID = 7L;
    private static final UUID ORDER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");

    private OrderSettlementService orderSettlementService;
    private OrderResultPublisher orderResultPublisher;
    private PortfolioRealtimePublisher portfolioRealtimePublisher;
    private OrderSettlementConsumer consumer;

    @BeforeEach
    void setUp() {
        orderSettlementService = mock(OrderSettlementService.class);
        orderResultPublisher = mock(OrderResultPublisher.class);
        portfolioRealtimePublisher = mock(PortfolioRealtimePublisher.class);
        consumer = new OrderSettlementConsumer(orderSettlementService, orderResultPublisher,
                portfolioRealtimePublisher, new KafkaTopicProperties("stg.", 3, 3));
    }

    private OrderResultEvent filled() {
        return OrderResultEvent.filled(ORDER_ID, 1L, OrderSide.BUY, 10L, 82_100L,
                OffsetDateTime.parse("2026-09-03T14:32:00+09:00"));
    }

    @Test
    @DisplayName("메시지의 orderId 로 체결하고, 체결(FILLED)이면 주문 결과와 최신 자산 현황을 발행한다")
    void filled_pushesOrderResultAndPortfolio() {
        OrderResultEvent filled = filled();
        given(orderSettlementService.settle(ORDER_ID)).willReturn(new SettlementOutcome(USER_ID, filled));

        consumer.onOrderAccepted(ORDER_ID.toString());

        then(orderResultPublisher).should().publish(USER_ID, filled);
        then(portfolioRealtimePublisher).should().publish(USER_ID);
    }

    @Test
    @DisplayName("거절(REJECTED)이면 주문 결과만 발행하고 자산 push 는 하지 않는다")
    void rejected_pushesOrderResultOnly() {
        OrderResultEvent rejected = OrderResultEvent.rejected(
                ORDER_ID, 1L, OrderSide.BUY, 10L, RejectReason.INSUFFICIENT_BALANCE);
        given(orderSettlementService.settle(ORDER_ID)).willReturn(new SettlementOutcome(USER_ID, rejected));

        consumer.onOrderAccepted(ORDER_ID.toString());

        then(orderResultPublisher).should().publish(USER_ID, rejected);
        then(portfolioRealtimePublisher).should(never()).publish(any());
    }

    @Test
    @DisplayName("중복 메시지(이미 처리된 주문, settle=null)면 아무것도 발행하지 않는다")
    void duplicate_publishesNothing() {
        given(orderSettlementService.settle(ORDER_ID)).willReturn(null);

        consumer.onOrderAccepted(ORDER_ID.toString());

        then(orderResultPublisher).should(never()).publish(any(), any());
        then(portfolioRealtimePublisher).should(never()).publish(any());
    }

    @Test
    @DisplayName("체결이 실패하면 예외를 그대로 던져 오프셋이 커밋되지 않게 한다(재처리 대상)")
    void settleFailure_propagates() {
        given(orderSettlementService.settle(ORDER_ID))
                .willThrow(new CannotAcquireLockException("deadlock detected"));

        assertThatThrownBy(() -> consumer.onOrderAccepted(ORDER_ID.toString()))
                .isInstanceOf(CannotAcquireLockException.class);
    }

    @Test
    @DisplayName("체결 후 결과 push 가 실패해도 예외를 던지지 않는다(재처리해도 결과를 다시 보낼 수 없으므로)")
    void pushFailure_swallowed() {
        OrderResultEvent filled = filled();
        given(orderSettlementService.settle(ORDER_ID)).willReturn(new SettlementOutcome(USER_ID, filled));
        willThrow(new IllegalStateException("broker down")).given(orderResultPublisher).publish(USER_ID, filled);

        assertThatCode(() -> consumer.onOrderAccepted(ORDER_ID.toString())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("토픽·컨슈머 그룹은 환경 prefix 를 따른다")
    void topicAndGroup_followEnvPrefix() {
        assertThat(consumer.topic()).isEqualTo("stg.order.accepted");
        assertThat(consumer.groupId()).isEqualTo("stg.order-settlement");
    }
}
