package com.nhyh.joojoo.global.game;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 시세 발행 리더 선출. 같은 DB를 공유하는 인스턴스 중 advisory lock을 쥔 1대만 리더가 되어,
 * 시세 엔진(PriceEngine)과 실시간 브로드캐스트 스케줄러가 발행하도록 한다(다중 인스턴스 이중 발행 방지).
 * 무중단 배포(Blue-Green) 전환 구간에 신·구 컨테이너가 잠깐 겹쳐도 발행 주체는 항상 1대다.
 *
 * <p>리더는 발행 시점마다 boolean 하나만 읽으므로 부담이 없고, 비리더만 주기적으로 획득을 재시도한다
 * (구가 살아있는 동안엔 즉시 false → 무시 가능한 비용). 리더의 전용 연결이 조용히 끊기면 PostgreSQL이
 * 락을 자동 해제하는데, 원래 리더가 이를 모르면 두 리더가 동시에 발행할 수 있다. 이를 막기 위해
 * 리더도 매 주기 연결 생존(SELECT 1)을 확인하고, 끊겼으면 스스로 강등한 뒤 재획득을 시도한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "game.engine", name = "enabled", havingValue = "true")
public class EngineLeadership {

    private final LeaderLock leaderLock;

    private volatile boolean leader = false;

    /** 시세 발행 여부의 단일 기준. 엔진·스케줄러가 발행 직전 읽는다(비용 무시 가능). */
    public boolean isLeader() {
        return leader;
    }

    /**
     * 리더 재선출(1초 주기).
     * <ul>
     *   <li>리더면 전용 연결 생존만 확인한다. 끊겼으면 강등 후 아래에서 재획득을 시도한다.</li>
     *   <li>비리더면 advisory lock 획득을 시도한다(구가 종료돼 락이 풀리면 여기서 승계).</li>
     * </ul>
     */
    @Scheduled(fixedDelay = 1000)
    void elect() {
        if (leader) {
            if (leaderLock.isConnectionAlive()) {
                return;
            }
            log.warn("[LEADER] 전용 연결 끊김 감지 → 리더 강등 후 재획득 시도");
            leaderLock.release();
            leader = false;
        }
        if (leaderLock.tryAcquire()) {
            leader = true;
            log.info("[LEADER] 시세 발행 리더 획득");
        }
    }

    /** 종료 시 리더십을 명시적으로 해제한다(연결이 끊겨도 자동 해제되므로 방어적). */
    @PreDestroy
    void shutdown() {
        leaderLock.release();
        leader = false;
        log.info("[LEADER] 리더십 해제(종료)");
    }
}
