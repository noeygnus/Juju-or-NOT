package com.nhyh.joojoo.domain.ranking.scheduler;

import com.nhyh.joojoo.domain.ranking.service.RankingSnapshotService;
import com.nhyh.joojoo.domain.ranking.store.RankingStore;
import com.nhyh.joojoo.global.game.GameClock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 랭킹 스냅샷을 주기적으로 갱신하는 스케줄러. 기본은 15분 주기이며 주기는 프로퍼티로 조정한다.
 * 최초 배포 등으로 스냅샷이 아예 비어 있으면 조회가 RANKING_NOT_READY 가 되므로, 그때만 기동 완료 시 1회 실행한다.
 *
 * <p>이미 스냅샷이 있으면(운영 중 재배포) 기동 시 재계산하지 않는다. 그렇지 않으면 스케줄 주기가 아닌 배포 시점에
 * 현재가로 성과가 재계산돼 순위가 튀기 때문. 데이터가 있는 한 조회는 최신 스냅샷 날짜 기준으로 서빙된다.
 *
 * <p>주말(토·일)에는 시세가 멈춰 성과가 변하지 않으므로 정시 갱신을 건너뛴다(불필요한 재계산·재기록 방지).
 *
 * <p>계산 중 예외가 나도 스케줄러 스레드가 멈추지 않도록 여기서 잡아 로그만 남긴다(다음 주기에 다시 시도).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RankingSnapshotScheduler {

    private final RankingSnapshotService rankingSnapshotService;
    private final RankingStore rankingStore;
    private final GameClock gameClock;

    /**
     * 매 15분(기본) 실행. 휴장일(주말 휴장 시 토·일)에는 시세가 멈춰 성과가 변하지 않으므로 건너뛴다
     * (현재 거래일은 직전 개장일이라 갱신해도 같은 값을 재기록할 뿐이다). 주말 개장 이후엔 토·일도 갱신한다.
     */
    @Scheduled(cron = "${ranking.snapshot.cron:0 0/15 * * * *}", zone = "Asia/Seoul")
    public void onSchedule() {
        if (!gameClock.isMarketDayNow()) {
            log.debug("휴장일에는 랭킹 스냅샷 갱신을 건너뛴다");
            return;
        }
        refresh("scheduled");
    }

    /**
     * 애플리케이션 기동 완료 시, 스냅샷이 하나도 없을 때만 1회 실행한다(최초 배포·빈 DB 대비).
     * 이미 데이터가 있으면 다음 정시까지 기존 스냅샷을 그대로 쓰고 기동 시 재계산은 건너뛴다.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        if (rankingStore.hasData()) {
            log.info("랭킹 스냅샷이 이미 있어 기동 시 갱신을 건너뜁니다 [startup-skip]");
            return;
        }
        refresh("startup");
    }

    private void refresh(String trigger) {
        long startedAt = System.currentTimeMillis();
        try {
            rankingSnapshotService.refresh();
            log.info("랭킹 스냅샷 갱신 완료 [{}] ({}ms)", trigger, System.currentTimeMillis() - startedAt);
        } catch (Exception e) {
            log.error("랭킹 스냅샷 갱신 실패 [{}]", trigger, e);
        }
    }
}
