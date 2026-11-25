package com.nhyh.joojoo.global.game;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EngineLeadershipTest {

    @Mock
    LeaderLock leaderLock;

    @InjectMocks
    EngineLeadership leadership;

    @Test
    @DisplayName("락 획득에 성공하면 리더가 된다")
    void becomesLeader_whenLockAcquired() {
        given(leaderLock.tryAcquire()).willReturn(true);

        leadership.elect();

        assertThat(leadership.isLeader()).isTrue();
    }

    @Test
    @DisplayName("락 획득에 실패하면 리더가 되지 않는다")
    void staysFollower_whenLockNotAcquired() {
        given(leaderLock.tryAcquire()).willReturn(false);

        leadership.elect();

        assertThat(leadership.isLeader()).isFalse();
    }

    @Test
    @DisplayName("리더이고 전용 연결이 살아있으면 리더를 유지하고 재획득을 시도하지 않는다")
    void keepsLeadership_whenConnectionAlive() {
        given(leaderLock.tryAcquire()).willReturn(true);
        leadership.elect();   // 리더 획득

        given(leaderLock.isConnectionAlive()).willReturn(true);
        leadership.elect();   // 유지

        assertThat(leadership.isLeader()).isTrue();
        then(leaderLock).should(never()).release();
        then(leaderLock).should(times(1)).tryAcquire();   // 유지 시엔 재획득 시도 없음
    }

    @Test
    @DisplayName("리더의 전용 연결이 끊기면 강등하고 락을 해제한다")
    void stepsDown_whenConnectionLost() {
        given(leaderLock.tryAcquire()).willReturn(true, false);   // 최초 획득 성공, 강등 후 재획득은 실패
        leadership.elect();   // 리더 획득

        given(leaderLock.isConnectionAlive()).willReturn(false);
        leadership.elect();   // 연결 끊김 → 강등

        assertThat(leadership.isLeader()).isFalse();
        then(leaderLock).should().release();
    }

    @Test
    @DisplayName("종료 시 리더십을 해제하고 리더 상태를 내린다")
    void releasesOnShutdown() {
        given(leaderLock.tryAcquire()).willReturn(true);
        leadership.elect();   // 리더 획득

        leadership.shutdown();

        assertThat(leadership.isLeader()).isFalse();
        then(leaderLock).should().release();
    }
}
