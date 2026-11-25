package com.nhyh.joojoo.stock.engine;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.game.ReplayCursor;
import com.nhyh.joojoo.stock.messaging.StockPriceBroadcaster;
import com.nhyh.joojoo.stock.messaging.StockRankingBroadcaster;
import com.nhyh.joojoo.stock.impact.PriceImpactState;
import com.nhyh.joojoo.stock.metrics.PriceTickMetrics;
import com.nhyh.joojoo.stock.repository.DailyPriceRepository;
import com.nhyh.joojoo.stock.repository.StockPriceRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PriceEngineLeadershipGuardTest {

    @Mock
    DailyPriceRepository dailyPriceRepository;
    @Mock
    StockPriceRepository stockPriceRepository;
    @Mock
    ReplayCursor replayCursor;
    @Mock
    BasePriceGenerator priceGenerator;
    @Mock
    VolumeSplitter volumeSplitter;
    @Mock
    EngineState engineState;
    @Mock
    GameClock gameClock;
    @Mock
    StockPriceBroadcaster broadcaster;
    @Mock
    StockRankingBroadcaster rankingBroadcaster;
    @Mock
    EngineLeadership leadership;
    @Mock
    PriceTickMetrics tickMetrics;
    @Mock
    PriceImpactState priceImpactState;

    @InjectMocks
    PriceEngine priceEngine;

    @Test
    @DisplayName("리더가 아니면 tick 은 시세 생성·발행·저장을 하지 않는다")
    void tick_doesNothing_whenNotLeader() {
        given(leadership.isLeader()).willReturn(false);

        priceEngine.tick();

        // 리더 가드가 가장 먼저 걸려 개폐장 판정·커서·발행·저장 어느 것도 호출되지 않는다.
        then(gameClock).shouldHaveNoInteractions();
        then(replayCursor).shouldHaveNoInteractions();
        then(broadcaster).shouldHaveNoInteractions();
        then(rankingBroadcaster).shouldHaveNoInteractions();
        then(stockPriceRepository).shouldHaveNoInteractions();
        then(engineState).shouldHaveNoInteractions();
        // 건너뛴 틱은 간격 계측 기준점을 지운다(재개 후 첫 간격이 공백 시간으로 오염되지 않도록).
        then(tickMetrics).should().reset();
        then(tickMetrics).shouldHaveNoMoreInteractions();
    }
}
