package com.nhyh.joojoo.stock.impact;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.global.game.EngineLeadership;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;

@ExtendWith(MockitoExtension.class)
class PriceImpactConsumerLeadershipTest {

    @Mock
    EngineLeadership leadership;
    @Mock
    KafkaListenerEndpointRegistry registry;
    @Mock
    MessageListenerContainer container;

    @InjectMocks
    PriceImpactConsumerLeadership sync;

    @BeforeEach
    void setUp() {
        given(registry.getListenerContainer(PriceImpactConsumer.LISTENER_ID)).willReturn(container);
    }

    @Test
    @DisplayName("리더가 되면 멈춰 있던 컨슈머를 시작한다")
    void 리더_승격_시작() {
        given(leadership.isLeader()).willReturn(true);
        given(container.isRunning()).willReturn(false);

        sync.sync();

        then(container).should().start();
    }

    @Test
    @DisplayName("리더에서 강등되면 돌고 있던 컨슈머를 멈춘다")
    void 리더_강등_정지() {
        given(leadership.isLeader()).willReturn(false);
        given(container.isRunning()).willReturn(true);

        sync.sync();

        then(container).should().stop();
    }

    @Test
    @DisplayName("상태가 이미 맞으면 아무것도 하지 않는다(리더+실행 중, 비리더+정지)")
    void 상태_일치_유지() {
        given(leadership.isLeader()).willReturn(true);
        given(container.isRunning()).willReturn(true);
        sync.sync();

        given(leadership.isLeader()).willReturn(false);
        given(container.isRunning()).willReturn(false);
        sync.sync();

        then(container).should(never()).start();
        then(container).should(never()).stop();
    }
}
