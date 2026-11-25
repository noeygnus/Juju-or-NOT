package com.nhyh.joojoo.domain.news.scheduler;

import com.nhyh.joojoo.domain.news.messaging.NewsBriefingPublisher;
import com.nhyh.joojoo.domain.news.service.NewsBriefingService;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 개장 중 매 15분 장 경계에 현재 장의 시장 브리핑을 전체 구독자에게 브로드캐스트한다.
 * 새 장이 시작되는 순간 모든 클라이언트가 동시에 브리핑을 받도록 하는 push 경로다.
 * (늦게 접속한 클라이언트는 구독 시 스냅샷으로 현재 장을 받으므로 누락되지 않는다.)
 *
 * <p>시세 엔진과 동일하게 {@code game.engine.enabled=true} 인 단일 인스턴스에서만 발행한다
 * (SimpleBroker 인메모리 전제, 다중 인스턴스 중복 발행 방지). {@code @EnableScheduling} 은 JoojooApplication 에 있다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "game.engine", name = "enabled", havingValue = "true")
public class NewsBriefingScheduler {

    private final NewsBriefingService newsBriefingService;
    private final NewsBriefingPublisher newsBriefingPublisher;
    private final GameClock gameClock;
    private final EngineLeadership engineLeadership;

    /**
     * 매 15분 경계(Asia/Seoul)에 현재 장 브리핑을 브로드캐스트한다.
     * 24시간 장이 있어 cron 은 종일 돌고, 개장 여부는 아래 isOpen() 가드가 판정한다(일반 장이면 09:00~17:45 만 발행).
     */
    @Scheduled(cron = "0 0,15,30,45 * * * *", zone = "Asia/Seoul")
    public void broadcastCurrentBriefing() {
        if (!engineLeadership.isLeader()) {
            return;   // 발행 리더가 아니면 발행하지 않는다(다중 인스턴스 이중 발행 방지).
        }
        if (!gameClock.isOpen()) {
            return;   // 폐장 중에는 발행하지 않는다.
        }
        try {
            newsBriefingPublisher.publish(newsBriefingService.currentEvent());
        } catch (Exception e) {
            // 스케줄러 스레드가 멈추지 않도록 여기서 잡고 다음 경계에 재시도한다.
            log.warn("Market briefing broadcast failed (ignored)", e);
        }
    }
}
