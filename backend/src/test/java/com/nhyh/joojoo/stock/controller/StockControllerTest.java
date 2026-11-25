package com.nhyh.joojoo.stock.controller;

import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.exception.GlobalExceptionHandler;
import com.nhyh.joojoo.stock.dto.ChartResponse;
import com.nhyh.joojoo.stock.dto.Interval;
import com.nhyh.joojoo.stock.dto.Period;
import com.nhyh.joojoo.stock.dto.StockDetailResponse;
import com.nhyh.joojoo.stock.dto.StockListResponse;
import com.nhyh.joojoo.stock.dto.StockRankingResponse;
import com.nhyh.joojoo.stock.dto.StockSummaryResponse;
import com.nhyh.joojoo.stock.service.StockChartService;
import com.nhyh.joojoo.stock.service.StockQueryService;
import com.nhyh.joojoo.stock.service.StockRankingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StockControllerTest {

    private static final long AUTH_USER_ID = 7L;

    private MockMvc mockMvc;
    private StockQueryService stockQueryService;
    private StockChartService stockChartService;
    private StockRankingService stockRankingService;

    @BeforeEach
    void setUp() {
        stockQueryService = Mockito.mock(StockQueryService.class);
        stockChartService = Mockito.mock(StockChartService.class);
        stockRankingService = Mockito.mock(StockRankingService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new StockController(stockQueryService, stockChartService, stockRankingService))
                .setControllerAdvice(new GlobalExceptionHandler())
                // @CurrentUserId Long userId 는 시큐리티 컨텍스트 없이 해석되지 않으므로,
                // 단위 테스트에서는 고정 userId 를 주입하는 리졸버로 대체한다.
                .setCustomArgumentResolvers(new CurrentUserIdStub(AUTH_USER_ID))
                .build();
    }

    // ----- 목록 조회 -----

    @Test
    @DisplayName("성공 시 200과 종목 목록을 공용 응답 포맷으로 반환한다")
    void getStocks_success() throws Exception {
        StockListResponse response = new StockListResponse(
                List.of(new StockSummaryResponse(
                        1L, null, "삼성전자", 80_000L, new BigDecimal("1.27"), 1_000L)),
                0, 10, 1, 1L);
        given(stockQueryService.getStocks(any(), eq(0), eq(10))).willReturn(response);

        mockMvc.perform(get("/api/v1/stocks?page=0&size=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("종목 목록 조회에 성공했습니다."))
                .andExpect(jsonPath("$.data.stocks[0].name").value("삼성전자"))
                .andExpect(jsonPath("$.data.stocks[0].currentPrice").value(80_000))
                .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    @DisplayName("파라미터가 없으면 기본값(scope=ALL, page=0, size=10)으로 서비스를 호출한다")
    void getStocks_usesDefaults() throws Exception {
        given(stockQueryService.getStocks(any(), eq(0), eq(10)))
                .willReturn(new StockListResponse(List.of(), 0, 10, 0, 0L));

        mockMvc.perform(get("/api/v1/stocks"))
                .andExpect(status().isOk());

        then(stockQueryService).should().getStocks(null, 0, 10);
    }

    @Test
    @DisplayName("scope가 ALL이 아니면 400 INVALID_SCOPE")
    void getStocks_invalidScope() throws Exception {
        mockMvc.perform(get("/api/v1/stocks?scope=OWNED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_SCOPE"));

        then(stockQueryService).should(never()).getStocks(any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("page가 음수면 400 INVALID_PAGE")
    void getStocks_invalidPage() throws Exception {
        mockMvc.perform(get("/api/v1/stocks?page=-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PAGE"));

        then(stockQueryService).should(never()).getStocks(any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("size가 1 미만이면 400 INVALID_SIZE")
    void getStocks_invalidSize() throws Exception {
        mockMvc.perform(get("/api/v1/stocks?size=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_SIZE"));

        then(stockQueryService).should(never()).getStocks(any(), anyInt(), anyInt());
    }

    // ----- 거래량 상위 종목 조회 -----

    @Test
    @DisplayName("성공 시 200과 asOf(+09:00)·거래량 상위 종목을 반환한다")
    void getRankings_success() throws Exception {
        StockRankingResponse response = new StockRankingResponse(
                OffsetDateTime.parse("2026-09-03T14:32:00+09:00"),
                List.of(
                        new StockRankingResponse.Item(1L, "삼성전자", 82_100L, new BigDecimal("1.20")),
                        new StockRankingResponse.Item(2L, "NAVER", 188_400L, new BigDecimal("-0.70"))));
        given(stockRankingService.getRankings(eq(AUTH_USER_ID), eq(5))).willReturn(response);

        mockMvc.perform(get("/api/v1/stocks/rankings?limit=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("거래량 상위 종목 조회에 성공했습니다."))
                .andExpect(jsonPath("$.data.asOf").value("2026-09-03T14:32:00+09:00"))
                .andExpect(jsonPath("$.data.stocks[0].stockId").value(1))
                .andExpect(jsonPath("$.data.stocks[0].name").value("삼성전자"))
                .andExpect(jsonPath("$.data.stocks[0].currentPrice").value(82_100))
                .andExpect(jsonPath("$.data.stocks[0].changeRate").value(1.20))
                .andExpect(jsonPath("$.data.stocks[1].changeRate").value(-0.70));
    }

    @Test
    @DisplayName("limit이 없으면 기본값 5로 서비스를 호출한다")
    void getRankings_usesDefaultLimit() throws Exception {
        given(stockRankingService.getRankings(eq(AUTH_USER_ID), eq(5)))
                .willReturn(new StockRankingResponse(
                        OffsetDateTime.parse("2026-09-03T14:32:00+09:00"), List.of()));

        mockMvc.perform(get("/api/v1/stocks/rankings"))
                .andExpect(status().isOk());

        then(stockRankingService).should().getRankings(AUTH_USER_ID, 5);
    }

    @Test
    @DisplayName("limit이 1 미만이거나 100 초과면 400 INVALID_LIMIT (서비스 미호출)")
    void getRankings_invalidLimit() throws Exception {
        mockMvc.perform(get("/api/v1/stocks/rankings?limit=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_LIMIT"));

        mockMvc.perform(get("/api/v1/stocks/rankings?limit=101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_LIMIT"));

        then(stockRankingService).should(never()).getRankings(any(), anyInt());
    }

    @Test
    @DisplayName("시장 데이터가 없으면 404 MARKET_DATA_NOT_FOUND")
    void getRankings_marketDataNotFound() throws Exception {
        given(stockRankingService.getRankings(eq(AUTH_USER_ID), eq(5)))
                .willThrow(new CustomException(ErrorCode.MARKET_DATA_NOT_FOUND));

        mockMvc.perform(get("/api/v1/stocks/rankings"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MARKET_DATA_NOT_FOUND"));
    }

    // ----- 상세 조회 -----

    @Test
    @DisplayName("성공 시 200과 종목 상세를 반환하고, 현재 userId로 서비스를 호출한다")
    void getStockDetail_success() throws Exception {
        StockDetailResponse response = new StockDetailResponse(
                1L, "삼성전자", "005930",
                82_100L, 1_000L, new BigDecimal("1.23"),
                81_200L, 82_500L, 80_900L, 15_234_000L,
                new StockDetailResponse.HoldingResponse(
                        10L, 78_500L, 821_000L, 36_000L, new BigDecimal("4.59")));
        given(stockQueryService.getStockDetail(eq(1L), any())).willReturn(response);

        mockMvc.perform(get("/api/v1/stocks/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("종목 상세 조회에 성공했습니다."))
                .andExpect(jsonPath("$.data.stockId").value(1))
                .andExpect(jsonPath("$.data.stockCode").value("005930"))
                .andExpect(jsonPath("$.data.currentPrice").value(82_100))
                .andExpect(jsonPath("$.data.changeAmount").value(1_000))
                .andExpect(jsonPath("$.data.holding.evaluationPnl").value(36_000))
                .andExpect(jsonPath("$.data.holding.returnRate").value(4.59));

        then(stockQueryService).should().getStockDetail(1L, AUTH_USER_ID);
    }

    @Test
    @DisplayName("미보유 종목이면 data.holding은 null로 반환한다")
    void getStockDetail_holdingNull() throws Exception {
        StockDetailResponse response = new StockDetailResponse(
                1L, "삼성전자", "005930",
                82_100L, 1_000L, new BigDecimal("1.23"),
                81_200L, 82_500L, 80_900L, 15_234_000L,
                null);
        given(stockQueryService.getStockDetail(eq(1L), any())).willReturn(response);

        mockMvc.perform(get("/api/v1/stocks/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.holding").isEmpty());
    }

    @Test
    @DisplayName("존재하지 않는 종목이면 404 STOCK_NOT_FOUND")
    void getStockDetail_stockNotFound() throws Exception {
        given(stockQueryService.getStockDetail(eq(999L), any()))
                .willThrow(new CustomException(ErrorCode.STOCK_NOT_FOUND));

        mockMvc.perform(get("/api/v1/stocks/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("STOCK_NOT_FOUND"));
    }

    @Test
    @DisplayName("시세 데이터가 없으면 404 MARKET_DATA_NOT_FOUND")
    void getStockDetail_marketDataNotFound() throws Exception {
        given(stockQueryService.getStockDetail(eq(1L), any()))
                .willThrow(new CustomException(ErrorCode.MARKET_DATA_NOT_FOUND));

        mockMvc.perform(get("/api/v1/stocks/1"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("MARKET_DATA_NOT_FOUND"));
    }

    @Test
    @DisplayName("stockId가 숫자가 아니면 400 INVALID_REQUEST (서비스 미호출)")
    void getStockDetail_invalidPathType() throws Exception {
        mockMvc.perform(get("/api/v1/stocks/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));

        then(stockQueryService).should(never()).getStockDetail(any(), any());
    }

    // ----- 차트 조회 -----

    @Test
    @DisplayName("성공 시 200과 차트를 반환하고, 파싱한 period·interval로 서비스를 호출한다")
    void getChart_success() throws Exception {
        given(stockChartService.getChart(eq(1L), any(), any()))
                .willReturn(new ChartResponse(List.of()));

        mockMvc.perform(get("/api/v1/stocks/1/chart?period=DAY&interval=MINUTE_3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("종목 차트 조회에 성공했습니다."))
                .andExpect(jsonPath("$.data.candles.length()").value(0));

        then(stockChartService).should().getChart(1L, Period.DAY, Interval.MINUTE_3);
    }

    @Test
    @DisplayName("캔들 time은 +09:00 오프셋 포함 ISO-8601로 직렬화된다")
    void getChart_serializesCandleTimeWithOffset() throws Exception {
        given(stockChartService.getChart(eq(1L), any(), any()))
                .willReturn(new ChartResponse(List.of(new ChartResponse.Candle(
                        OffsetDateTime.parse("2026-09-03T09:00:00+09:00"),
                        81_000, 81_300, 80_900, 81_200, 152_300))));

        mockMvc.perform(get("/api/v1/stocks/1/chart?period=DAY&interval=MINUTE_3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candles[0].time").value("2026-09-03T09:00:00+09:00"))
                .andExpect(jsonPath("$.data.candles[0].open").value(81_000))
                .andExpect(jsonPath("$.data.candles[0].close").value(81_200))
                .andExpect(jsonPath("$.data.candles[0].volume").value(152_300));
    }

    @Test
    @DisplayName("period가 없거나 잘못되면 400 INVALID_PERIOD (서비스 미호출)")
    void getChart_invalidPeriod() throws Exception {
        mockMvc.perform(get("/api/v1/stocks/1/chart?interval=MINUTE_3"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PERIOD"));

        mockMvc.perform(get("/api/v1/stocks/1/chart?period=YEAR&interval=MINUTE_3"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PERIOD"));

        then(stockChartService).should(never()).getChart(any(), any(), any());
    }

    @Test
    @DisplayName("interval이 없거나 잘못되면 400 INVALID_INTERVAL (서비스 미호출)")
    void getChart_invalidInterval() throws Exception {
        mockMvc.perform(get("/api/v1/stocks/1/chart?period=DAY"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INTERVAL"));

        mockMvc.perform(get("/api/v1/stocks/1/chart?period=DAY&interval=MINUTE_2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INTERVAL"));

        then(stockChartService).should(never()).getChart(any(), any(), any());
    }

    @Test
    @DisplayName("지원하지 않는 기간·봉 조합이면 400 INVALID_CHART_INTERVAL (서비스 미호출)")
    void getChart_invalidCombo() throws Exception {
        mockMvc.perform(get("/api/v1/stocks/1/chart?period=DAY&interval=HOUR_1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_CHART_INTERVAL"));

        then(stockChartService).should(never()).getChart(any(), any(), any());
    }

    /**
     * standaloneSetup 환경에서 @CurrentUserId Long 파라미터에 고정 userId를 주입한다.
     */
    private record CurrentUserIdStub(Long userId) implements HandlerMethodArgumentResolver {

        @Override
        public boolean supportsParameter(MethodParameter parameter) {
            return parameter.hasParameterAnnotation(CurrentUserId.class)
                    && parameter.getParameterType().equals(Long.class);
        }

        @Override
        public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                      NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
            return userId;
        }
    }
}
