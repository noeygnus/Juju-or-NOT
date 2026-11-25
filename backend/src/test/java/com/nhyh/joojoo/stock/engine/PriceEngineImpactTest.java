package com.nhyh.joojoo.stock.engine;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.nhyh.joojoo.global.game.CursorPosition;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.game.ReplayCursor;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.stock.entity.DailyPrice;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.impact.PriceImpactProperties;
import com.nhyh.joojoo.stock.impact.PriceImpactState;
import com.nhyh.joojoo.stock.messaging.StockPriceBroadcaster;
import com.nhyh.joojoo.stock.messaging.StockRankingBroadcaster;
import com.nhyh.joojoo.stock.metrics.PriceTickMetrics;
import com.nhyh.joojoo.stock.repository.DailyPriceRepository;
import com.nhyh.joojoo.stock.repository.StockPriceRepository;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 시세 엔진 틱에 가격 임팩트가 적용되는지 검증한다. base 시세(10,000원)는 생성기 목으로 고정하고,
 * 임팩트 상태는 실제 객체를 써서 "체결 누적 → 틱 반영 → 저장·방송 가격" 흐름을 확인한다.
 */
@ExtendWith(MockitoExtension.class)
class PriceEngineImpactTest {

    private static final long STOCK_ID = 1L;
    private static final long BASE_PRICE = 10_000L;
    private static final ZonedDateTime MINUTE = ZonedDateTime.parse("2026-09-25T10:00:00+09:00[Asia/Seoul]");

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
    @Spy
    PriceImpactState priceImpactState = new PriceImpactState(new PriceImpactProperties(0.0005, 0.05, 0.98));

    @InjectMocks
    PriceEngine priceEngine;

    @BeforeEach
    void setUp() {
        Stock stock = Stock.builder().code("005930").name("삼성전자").build();
        ReflectionTestUtils.setField(stock, "id", STOCK_ID);
        given(dailyPriceRepository.findAllByOrderByStock_IdAscTradeDateAsc()).willReturn(List.of(
                DailyPrice.builder().stock(stock).tradeDate(LocalDate.of(2024, 1, 2))
                        .openPrice(9_800L).highPrice(10_200L).lowPrice(9_700L).closePrice(10_100L)
                        .volume(1_500L).build()));
        priceEngine.loadBars();

        given(leadership.isLeader()).willReturn(true);
        given(gameClock.isOpen()).willReturn(true);
        given(gameClock.currentMinuteStart()).willReturn(MINUTE);
        given(replayCursor.position(anyInt())).willReturn(new CursorPosition(0, 0.5));
        given(volumeSplitter.split(anyLong(), anyInt(), any())).willReturn(new long[15]);
        given(priceGenerator.next(any(), anyDouble(), anyDouble(), anyDouble()))
                .willReturn(new PriceTick(BASE_PRICE, 12.5));
        given(engineState.recordTick(anyLong(), any(), anyLong(), anyLong())).willReturn(Optional.empty());
    }

    @Test
    @DisplayName("체결이 없으면 base 시세 그대로 저장·방송한다")
    void 체결_없음_base_그대로() {
        priceEngine.tick();

        then(engineState).should().recordTick(eq(STOCK_ID), eq(MINUTE.toInstant()), eq(BASE_PRICE), anyLong());
        then(broadcaster).should().broadcast(eq(STOCK_ID), eq(BASE_PRICE), anyLong());
    }

    @Test
    @DisplayName("순매수 20주가 쌓이면 다음 틱 시세는 base 의 +1% 로 저장·방송된다(체결가 조회도 이 값을 본다)")
    void 순매수_반영() {
        priceImpactState.recordFill(STOCK_ID, OrderSide.BUY, 20);

        priceEngine.tick();

        then(engineState).should().recordTick(eq(STOCK_ID), eq(MINUTE.toInstant()), eq(10_100L), anyLong());
        then(broadcaster).should().broadcast(eq(STOCK_ID), eq(10_100L), anyLong());
    }

    @Test
    @DisplayName("노이즈 상태는 임팩트와 무관하게 base 생성기 값으로 이어 간다")
    void 노이즈는_base_기준() {
        priceImpactState.recordFill(STOCK_ID, OrderSide.BUY, 20);

        priceEngine.tick();

        then(engineState).should().setNoise(STOCK_ID, 12.5);
    }

    @Test
    @DisplayName("다음 틱엔 임팩트가 감쇠해 base 쪽으로 돌아간다(+1% → +0.98%)")
    void 다음_틱_감쇠() {
        priceImpactState.recordFill(STOCK_ID, OrderSide.BUY, 20);
        priceEngine.tick();

        priceEngine.tick();

        then(engineState).should().recordTick(eq(STOCK_ID), eq(MINUTE.toInstant()), eq(10_098L), anyLong());
    }
}
