package com.nhyh.joojoo.domain.ranking.scheduler;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.ranking.service.RankingSnapshotService;
import com.nhyh.joojoo.domain.ranking.store.RankingStore;
import com.nhyh.joojoo.global.game.GameClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RankingSnapshotSchedulerTest {

    @Mock
    RankingSnapshotService rankingSnapshotService;
    @Mock
    RankingStore rankingStore;
    @Mock
    GameClock gameClock;

    @InjectMocks
    RankingSnapshotScheduler scheduler;

    @Test
    @DisplayName("개장일 스케줄 실행 시 랭킹 스냅샷을 갱신한다")
    void refreshesOnWeekday() {
        given(gameClock.isMarketDayNow()).willReturn(true);

        scheduler.onSchedule();

        then(rankingSnapshotService).should().refresh();
    }

    @Test
    @DisplayName("휴장일(주말 휴장 시 토·일) 스케줄 실행은 갱신을 건너뛴다")
    void skipsOnWeekend() {
        given(gameClock.isMarketDayNow()).willReturn(false);

        scheduler.onSchedule();

        then(rankingSnapshotService).should(never()).refresh();
    }

    @Test
    @DisplayName("기동 시 스냅샷이 비어 있으면 갱신한다")
    void startupRefreshes_whenEmpty() {
        given(rankingStore.hasData()).willReturn(false);

        scheduler.onStartup();

        then(rankingSnapshotService).should().refresh();
    }

    @Test
    @DisplayName("기동 시 스냅샷이 이미 있으면 갱신하지 않는다")
    void startupSkips_whenHasData() {
        given(rankingStore.hasData()).willReturn(true);

        scheduler.onStartup();

        then(rankingSnapshotService).should(never()).refresh();
    }
}
