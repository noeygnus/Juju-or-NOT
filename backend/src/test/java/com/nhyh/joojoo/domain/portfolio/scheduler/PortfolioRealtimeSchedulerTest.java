package com.nhyh.joojoo.domain.portfolio.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.portfolio.messaging.PortfolioRealtimePublisher;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PortfolioRealtimeSchedulerTest {

    @Mock
    HoldingRepository holdingRepository;
    @Mock
    PortfolioRealtimePublisher portfolioRealtimePublisher;
    @Mock
    GameClock gameClock;
    @Mock
    EngineLeadership engineLeadership;

    @InjectMocks
    PortfolioRealtimeScheduler scheduler;

    @Test
    @DisplayName("장중이면 보유 종목이 있는 사용자 각각에게 자산 현황을 push 한다")
    void pushesEachHolder_whenOpen() {
        given(engineLeadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(true);
        given(holdingRepository.findDistinctActiveUserIdsWithHoldings()).willReturn(List.of(7L, 8L));

        scheduler.pushHoldersPortfolio();

        then(portfolioRealtimePublisher).should().publish(7L);
        then(portfolioRealtimePublisher).should().publish(8L);
    }

    @Test
    @DisplayName("발행 리더가 아니면 개폐장 판정도, push 도 하지 않는다")
    void skips_whenNotLeader() {
        given(engineLeadership.isLeader()).willReturn(false);

        scheduler.pushHoldersPortfolio();

        then(gameClock).should(never()).isOpen();
        then(holdingRepository).should(never()).findDistinctActiveUserIdsWithHoldings();
        then(portfolioRealtimePublisher).should(never()).publish(any());
    }

    @Test
    @DisplayName("폐장 중이면 보유자 조회도, push 도 하지 않는다")
    void skips_whenClosed() {
        given(engineLeadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(false);

        scheduler.pushHoldersPortfolio();

        then(holdingRepository).should(never()).findDistinctActiveUserIdsWithHoldings();
        then(portfolioRealtimePublisher).should(never()).publish(any());
    }

    @Test
    @DisplayName("한 보유자 push 가 실패해도 나머지 보유자에게는 계속 push 한다")
    void oneFailure_doesNotStopOthers() {
        given(engineLeadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(true);
        given(holdingRepository.findDistinctActiveUserIdsWithHoldings()).willReturn(List.of(7L, 8L));
        willThrow(new RuntimeException("boom")).given(portfolioRealtimePublisher).publish(7L);

        scheduler.pushHoldersPortfolio();

        then(portfolioRealtimePublisher).should().publish(7L);
        then(portfolioRealtimePublisher).should().publish(8L);
    }

    @Test
    @DisplayName("보유자가 없으면 아무에게도 push 하지 않는다")
    void noHolders_pushesNothing() {
        given(engineLeadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(true);
        given(holdingRepository.findDistinctActiveUserIdsWithHoldings()).willReturn(List.of());

        scheduler.pushHoldersPortfolio();

        then(portfolioRealtimePublisher).should(never()).publish(any());
    }
}
