package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.stock.dto.StockDetailResponse;
import com.nhyh.joojoo.stock.dto.StockListResponse;
import com.nhyh.joojoo.stock.dto.StockSummaryResponse;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class StockQueryServiceTest {

    @Mock
    StockRepository stockRepository;

    @Mock
    HoldingRepository holdingRepository;

    @Mock
    GameQuoteService gameQuoteService;

    @InjectMocks
    StockQueryService stockQueryService;

    // ----- 목록 조회 -----

    @Test
    @DisplayName("keyword가 없으면 전체 종목을 페이징 조회하고 현재 게임 시세를 담아 반환한다")
    void getStocks_noKeyword_usesFindAll() {
        Stock stock = createStock(1L, "005930", "삼성전자");
        given(stockRepository.findAll(any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(stock), PageRequest.of(0, 10), 1));
        given(gameQuoteService.currentQuote(1L))
                .willReturn(Optional.of(new GameQuote(80_000, 79_000, 80_500, 78_500, 1_000, 79_000L)));

        StockListResponse result = stockQueryService.getStocks(null, 0, 10);

        StockSummaryResponse summary = result.stocks().get(0);
        assertThat(summary.stockId()).isEqualTo(1L);
        assertThat(summary.name()).isEqualTo("삼성전자");
        assertThat(summary.currentPrice()).isEqualTo(80_000);
        assertThat(summary.volume()).isEqualTo(1_000);
        assertThat(result.totalElements()).isEqualTo(1);
        then(stockRepository).should().findAll(any(Pageable.class));
    }

    @Test
    @DisplayName("keyword가 있으면 종목명/코드 검색으로 조회한다 (findAll 미사용)")
    void getStocks_withKeyword_usesSearch() {
        Stock stock = createStock(1L, "005930", "삼성전자");
        given(stockRepository.findByAliasNameContainingIgnoreCaseOrCodeContainingIgnoreCase(
                eq("삼성"), eq("삼성"), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(stock), PageRequest.of(0, 10), 1));
        given(gameQuoteService.currentQuote(1L))
                .willReturn(Optional.of(new GameQuote(80_000, 80_000, 80_000, 80_000, 1_000, null)));

        StockListResponse result = stockQueryService.getStocks("삼성", 0, 10);

        assertThat(result.stocks()).hasSize(1);
        then(stockRepository).should()
                .findByAliasNameContainingIgnoreCaseOrCodeContainingIgnoreCase(eq("삼성"), eq("삼성"), any(Pageable.class));
        then(stockRepository).should(never()).findAll(any(Pageable.class));
    }

    @Test
    @DisplayName("전일 종가 대비 등락률을 소수 2자리로 계산한다")
    void toSummary_calculatesChangeRate() {
        // 79000 -> 80000, (80000-79000)/79000*100 = 1.2658... -> 1.27
        Stock stock = createStock(1L, "005930", "삼성전자");
        given(stockRepository.findAll(any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(stock), PageRequest.of(0, 10), 1));
        given(gameQuoteService.currentQuote(1L))
                .willReturn(Optional.of(new GameQuote(80_000, 79_000, 80_500, 78_500, 1_000, 79_000L)));

        StockSummaryResponse summary = stockQueryService.getStocks(null, 0, 10).stocks().get(0);

        assertThat(summary.changeRate()).isEqualByComparingTo(new BigDecimal("1.27"));
    }

    @Test
    @DisplayName("전일 종가가 없으면(prevClose=null) 등락률은 0이다")
    void toSummary_changeRateZero_whenNoPrevClose() {
        Stock stock = createStock(1L, "005930", "삼성전자");
        given(stockRepository.findAll(any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(stock), PageRequest.of(0, 10), 1));
        given(gameQuoteService.currentQuote(1L))
                .willReturn(Optional.of(new GameQuote(80_000, 80_000, 80_000, 80_000, 1_000, null)));

        StockSummaryResponse summary = stockQueryService.getStocks(null, 0, 10).stocks().get(0);

        assertThat(summary.currentPrice()).isEqualTo(80_000);
        assertThat(summary.changeRate()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("게임 시세가 없으면 현재가·등락률·거래량을 0으로 반환한다 (예외 없이)")
    void toSummary_returnsZero_whenNoQuote() {
        Stock stock = createStock(1L, "005930", "삼성전자");
        given(stockRepository.findAll(any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(stock), PageRequest.of(0, 10), 1));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.empty());

        StockSummaryResponse summary = stockQueryService.getStocks(null, 0, 10).stocks().get(0);

        assertThat(summary.currentPrice()).isZero();
        assertThat(summary.volume()).isZero();
        assertThat(summary.changeRate()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    // ----- 상세 조회 -----

    @Test
    @DisplayName("보유 중이면 현재가·전일 대비·시고저·거래량과 평가 손익을 함께 반환한다")
    void getStockDetail_withHolding_calculatesPnl() {
        // 현재가 82100, 전일 81100 -> change 1000 / 1.23%
        // 보유 10주 @78500 -> 평가 821000, 손익 36000, 수익률 4.59%
        Stock stock = createStock(1L, "005930", "삼성전자");
        given(stockRepository.findById(1L)).willReturn(Optional.of(stock));
        given(gameQuoteService.currentQuote(1L))
                .willReturn(Optional.of(new GameQuote(82_100, 81_200, 82_500, 80_900, 15_234_000, 81_100L)));
        given(holdingRepository.findByUserIdAndStockId(7L, 1L))
                .willReturn(Optional.of(holding(7L, 1L, 10L, 78_500L)));

        StockDetailResponse result = stockQueryService.getStockDetail(1L, 7L);

        assertThat(result.currentPrice()).isEqualTo(82_100);
        assertThat(result.changeAmount()).isEqualTo(1_000);
        assertThat(result.changeRate()).isEqualByComparingTo(new BigDecimal("1.23"));
        assertThat(result.openPrice()).isEqualTo(81_200);
        assertThat(result.highPrice()).isEqualTo(82_500);
        assertThat(result.lowPrice()).isEqualTo(80_900);
        assertThat(result.volume()).isEqualTo(15_234_000);
        assertThat(result.holding().evaluationPnl()).isEqualTo(36_000);
        assertThat(result.holding().returnRate()).isEqualByComparingTo(new BigDecimal("4.59"));
    }

    @Test
    @DisplayName("미보유 종목이면 holding은 null이고 시세는 정상 반환한다")
    void getStockDetail_notHolding_returnsHoldingNull() {
        Stock stock = createStock(1L, "005930", "삼성전자");
        given(stockRepository.findById(1L)).willReturn(Optional.of(stock));
        given(gameQuoteService.currentQuote(1L))
                .willReturn(Optional.of(new GameQuote(82_100, 81_200, 82_500, 80_900, 15_234_000, 81_100L)));
        given(holdingRepository.findByUserIdAndStockId(7L, 1L)).willReturn(Optional.empty());

        StockDetailResponse result = stockQueryService.getStockDetail(1L, 7L);

        assertThat(result.currentPrice()).isEqualTo(82_100);
        assertThat(result.changeAmount()).isEqualTo(1_000);
        assertThat(result.holding()).isNull();
    }

    @Test
    @DisplayName("전일 종가가 없으면 전일 대비 변동/등락률은 0이다")
    void getStockDetail_noPrevClose_changeZero() {
        Stock stock = createStock(1L, "005930", "삼성전자");
        given(stockRepository.findById(1L)).willReturn(Optional.of(stock));
        given(gameQuoteService.currentQuote(1L))
                .willReturn(Optional.of(new GameQuote(80_000, 80_000, 80_000, 80_000, 1_000, null)));
        given(holdingRepository.findByUserIdAndStockId(7L, 1L)).willReturn(Optional.empty());

        StockDetailResponse result = stockQueryService.getStockDetail(1L, 7L);

        assertThat(result.currentPrice()).isEqualTo(80_000);
        assertThat(result.changeAmount()).isZero();
        assertThat(result.changeRate()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("존재하지 않는 종목이면 STOCK_NOT_FOUND 예외를 던진다")
    void getStockDetail_stockNotFound() {
        given(stockRepository.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> stockQueryService.getStockDetail(999L, 7L))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.STOCK_NOT_FOUND);
    }

    @Test
    @DisplayName("게임 시세가 없으면 MARKET_DATA_NOT_FOUND 예외를 던진다")
    void getStockDetail_marketDataNotFound() {
        Stock stock = createStock(1L, "005930", "삼성전자");
        given(stockRepository.findById(1L)).willReturn(Optional.of(stock));
        given(gameQuoteService.currentQuote(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> stockQueryService.getStockDetail(1L, 7L))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.MARKET_DATA_NOT_FOUND);
    }

    // ----- helpers -----

    private Stock createStock(Long id, String code, String name) {
        // 화면 표시값은 aliasName. 단위 테스트에선 실명과 동일 값으로 채워 기대값을 단순화한다.
        Stock stock = Stock.builder().code(code).name(name).aliasName(name).build();
        ReflectionTestUtils.setField(stock, "id", id);
        return stock;
    }

    private Holding holding(Long userId, Long stockId, Long quantity, Long averagePrice) {
        return Holding.builder()
                .userId(userId)
                .stockId(stockId)
                .quantity(quantity)
                .averagePrice(averagePrice)
                .build();
    }
}
