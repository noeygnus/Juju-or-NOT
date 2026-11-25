package com.nhyh.joojoo.domain.ranking.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;

import com.nhyh.joojoo.domain.ranking.messaging.RankingRealtimeBroadcaster;
import com.nhyh.joojoo.domain.ranking.metrics.RankingPushMetrics;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * 랭킹 실시간 push 의 지연 계측 검증.
 *
 * <p>랭킹 값의 정확성은 {@link RankingRealtimeBroadcaster} 테스트가 증명하고, 여기서는
 * <b>{@code ranking.push.delay} 가 분 경계 기준 오프셋으로, 실제 발행하는 주기에만 기록되는지</b>를 본다.
 * 실제 {@link RankingPushMetrics}에 {@link SimpleMeterRegistry}를 물려 값을 직접 읽는다.
 */
@ExtendWith(MockitoExtension.class)
class RankingRealtimeSchedulerTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    @Mock
    private RankingRealtimeBroadcaster rankingRealtimeBroadcaster;
    @Mock
    private GameClock gameClock;
    @Mock
    private EngineLeadership engineLeadership;

    private MeterRegistry registry;
    private RankingRealtimeScheduler scheduler;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        scheduler = new RankingRealtimeScheduler(
                rankingRealtimeBroadcaster, gameClock, engineLeadership, new RankingPushMetrics(registry));
    }

    private io.micrometer.core.instrument.Timer delayTimer() {
        return registry.get("ranking.push.delay").timer();
    }

    /** 장중 리더 상태로 두고, push 시각을 09:30:mm:ss 로 고정한다. */
    private void pushingAt(int second, int millis) {
        given(engineLeadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(true);
        given(gameClock.now()).willReturn(ZonedDateTime.of(2026, 9, 23, 9, 30, second, millis * 1_000_000, ZONE));
    }

    @Test
    @DisplayName("발행 시각의 분 경계 오프셋이 지연으로 1회 기록된다")
    void 지연_기록() {
        pushingAt(12, 500);

        scheduler.pushReturnRateRanking();

        assertThat(delayTimer().count()).isEqualTo(1L);
        assertThat(delayTimer().totalTime(TimeUnit.SECONDS)).isEqualTo(12.5);
    }

    @Test
    @DisplayName("정시(00초)에 발행하면 지연은 0 으로 기록된다")
    void 정시_발행() {
        pushingAt(0, 0);

        scheduler.pushReturnRateRanking();

        assertThat(delayTimer().count()).isEqualTo(1L);
        assertThat(delayTimer().totalTime(TimeUnit.SECONDS)).isZero();
    }

    @Test
    @DisplayName("발행 리더가 아니면 기록하지 않는다")
    void 리더_아님() {
        given(engineLeadership.isLeader()).willReturn(false);

        scheduler.pushReturnRateRanking();

        assertThat(registry.find("ranking.push.delay").timer().count()).isZero();
    }

    @Test
    @DisplayName("폐장 중이면 기록하지 않는다")
    void 폐장() {
        given(engineLeadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(false);

        scheduler.pushReturnRateRanking();

        assertThat(registry.find("ranking.push.delay").timer().count()).isZero();
    }

    @Test
    @DisplayName("broadcast 가 실패해도 예외를 전파하지 않고 지연은 기록된다")
    void 발행_실패() {
        pushingAt(3, 0);
        willThrow(new IllegalStateException("boom")).given(rankingRealtimeBroadcaster).broadcast();

        assertThatCode(scheduler::pushReturnRateRanking).doesNotThrowAnyException();

        assertThat(delayTimer().count()).isEqualTo(1L);
    }
}
