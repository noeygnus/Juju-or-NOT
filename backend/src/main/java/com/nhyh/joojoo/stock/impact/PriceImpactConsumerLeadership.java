package com.nhyh.joojoo.stock.impact;

import com.nhyh.joojoo.global.game.EngineLeadership;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 가격 임팩트 컨슈머를 시세 엔진 리더십에 맞춰 켜고 끈다. 리더가 되면 시작, 강등되면 정지.
 *
 * <p>리더십은 {@link EngineLeadership}이 1초마다 재선출하므로 여기서도 1초마다 상태를 맞춘다. 전환 사이 최대 1초 동안
 * 들어온 체결은 사라지지 않고 Kafka 에 남아 있다가, 컨테이너가 켜지는 인스턴스가 커밋된 오프셋부터 읽는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "game.engine", name = "enabled", havingValue = "true")
public class PriceImpactConsumerLeadership {

    private final EngineLeadership leadership;
    private final KafkaListenerEndpointRegistry registry;

    @Scheduled(fixedDelay = 1000)
    void sync() {
        MessageListenerContainer container = registry.getListenerContainer(PriceImpactConsumer.LISTENER_ID);
        if (container == null) {
            return;
        }
        boolean leader = leadership.isLeader();
        if (leader && !container.isRunning()) {
            container.start();
            log.info("[IMPACT] 리더 → 가격 임팩트 컨슈머 시작");
        } else if (!leader && container.isRunning()) {
            container.stop();
            log.info("[IMPACT] 리더 아님 → 가격 임팩트 컨슈머 정지");
        }
    }
}
