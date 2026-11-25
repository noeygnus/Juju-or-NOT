package com.nhyh.joojoo.domain.ranking.scheduler;

import com.nhyh.joojoo.domain.ranking.messaging.RankingRealtimeBroadcaster;
import com.nhyh.joojoo.domain.ranking.metrics.RankingPushMetrics;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 장중 시세 변동을 반영한 수익률 랭킹을 주기적으로(기본 1분) {@code /topic/rankings/return-rate} 로 broadcast 한다.
 *
 * <p>수익률은 총자산(현재가 반영)으로 바뀌므로, 시세가 움직이는 <b>장중에만</b> 갱신한다. 폐장 중에는 시세가
 * 변하지 않아 발행하지 않는다(직전 값 유지). 15분 주기 DB 스냅샷({@link RankingSnapshotScheduler})은 그대로
 * 이력·영속·REST 초기 로드를 담당하고, 이 스케줄러는 인메모리 재계산 결과만 실시간으로 밀어준다(DB 쓰기 없음).
 *
 * <p>시세를 생성하는 인스턴스에서만 의미가 있으므로 가격 엔진과 동일하게 {@code game.engine.enabled=true} 일 때만
 * 활성화한다(다중 인스턴스 중복 발행 방지). 계산 중 예외가 나도 스케줄러 스레드가 멈추지 않도록 여기서 잡는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "game.engine", name = "enabled", havingValue = "true")
public class RankingRealtimeScheduler {

    private final RankingRealtimeBroadcaster rankingRealtimeBroadcaster;
    private final GameClock gameClock;
    private final EngineLeadership engineLeadership;
    private final RankingPushMetrics rankingPushMetrics;

    /**
     * 현재가 기준 수익률 랭킹을 재계산해 push 한다. 주기는 {@code ranking.realtime.cron}(기본 매분 00초).
     *
     * <p>이전에는 {@code fixedDelay}(직전 실행 <b>종료</b> + 60초)였으나, 그러면 매 주기마다 랭킹 계산에
     * 걸린 시간이 간격에 누적되어 "1분 주기" 자체가 지켜지지 않았다(63초·65초…로 벌어짐). 기준점도 앱
     * 부팅 시각이라 벽시계와 무관했다. cron 으로 바꿔 매분 00초에 고정한다.
     *
     * <p>지연 정도는 {@code ranking_push_delay_seconds} 로 계측된다(전후 비교용).
     */
    @Scheduled(cron = "${ranking.realtime.cron:0 * * * * *}", zone = "Asia/Seoul")
    public void pushReturnRateRanking() {
        if (!engineLeadership.isLeader()) {
            return;   // 발행 리더가 아니면 발행하지 않는다(다중 인스턴스 이중 발행 방지).
        }
        if (!gameClock.isOpen()) {
            return;   // 폐장 중에는 시세 변동이 없어 발행하지 않는다.
        }
        try {
            // 실제 발행 직전 시각을 분 경계와 비교해 기록한다(가드로 건너뛴 주기는 계측 대상이 아니다).
            rankingPushMetrics.recordDelay(gameClock.now());
            rankingRealtimeBroadcaster.broadcast();
        } catch (Exception e) {
            // 스케줄러 스레드가 멈추지 않도록 여기서 잡고 다음 주기에 재시도한다.
            log.warn("Ranking realtime scheduler failed (ignored)", e);
        }
    }
}
