package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.util.Percentages;
import com.nhyh.joojoo.stock.dto.StockDetailResponse;
import com.nhyh.joojoo.stock.dto.StockListResponse;
import com.nhyh.joojoo.stock.dto.StockSummaryResponse;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockQueryService {

    private final StockRepository stockRepository;
    private final HoldingRepository holdingRepository;
    private final GameQuoteService gameQuoteService;

    /**
     * 종목 목록 한 페이지를 조회한다.
     * keyword가 있으면 종목명/코드로 검색하고, 각 종목의 현재 게임 시세(현재가·등락률·거래량)를 함께 담아 반환한다.
     */
    public StockListResponse getStocks(String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);

        Page<Stock> stockPage = (keyword == null || keyword.isBlank())
                ? stockRepository.findAll(pageable)
                : stockRepository.findByAliasNameContainingIgnoreCaseOrCodeContainingIgnoreCase(
                        keyword, keyword, pageable);

        List<StockSummaryResponse> stocks = stockPage.getContent().stream()
                .map(this::toSummary)
                .toList();

        return new StockListResponse(
                stocks,
                stockPage.getNumber(),
                stockPage.getSize(),
                stockPage.getTotalPages(),
                stockPage.getTotalElements()
        );
    }

    /**
     * 종목 상세를 조회한다.
     * 현재가·시고저·거래량은 현재 게임 시세에서, 등락은 직전 15분 경계 종가(기준가)와 비교해 계산한다.
     * 사용자가 해당 종목을 보유 중이면 평가 손익까지 담고, 미보유면 holding=null.
     */
    public StockDetailResponse getStockDetail(Long stockId, Long userId) {
        Stock stock = stockRepository.findById(stockId)
                .orElseThrow(() -> new CustomException(ErrorCode.STOCK_NOT_FOUND));

        GameQuote quote = gameQuoteService.currentQuote(stockId)
                .orElseThrow(() -> new CustomException(ErrorCode.MARKET_DATA_NOT_FOUND));

        long currentPrice = quote.currentPrice();
        // 기준가(직전 15분 경계 종가) 대비 변동·등락률 계산은 GameQuote에 위임한다 (기준 봉 없으면 0).
        long changeAmount = quote.changeAmount();
        BigDecimal changeRate = quote.changeRate();

        StockDetailResponse.HoldingResponse holding = holdingRepository
                .findByUserIdAndStockId(userId, stockId)
                .map(h -> toHolding(h, currentPrice))
                .orElse(null);

        return new StockDetailResponse(
                stock.getId(),
                stock.getAliasName(),
                stock.getCode(),
                currentPrice,
                changeAmount,
                changeRate,
                quote.open(),
                quote.high(),
                quote.low(),
                quote.volume(),
                holding
        );
    }

    /**
     * 종목 하나를 화면용 요약(현재가·등락률·거래량 포함)으로 변환한다.
     * 현재가·거래량은 현재 게임 시세에서, 등락률은 직전 15분 경계 종가(기준가)와 비교해 계산한다.
     * 게임 시세가 아직 없는 종목은 목록에서 제외하지 않고 시세만 0으로 반환한다.
     */
    private StockSummaryResponse toSummary(Stock stock) {
        long currentPrice = 0;
        long volume = 0;
        BigDecimal changeRate = BigDecimal.ZERO;

        GameQuote quote = gameQuoteService.currentQuote(stock.getId()).orElse(null);
        if (quote != null) {
            currentPrice = quote.currentPrice();
            volume = quote.volume();
            changeRate = quote.changeRate();
        }

        return new StockSummaryResponse(
                stock.getId(),
                stock.getLogoUrl(),
                stock.getAliasName(),
                currentPrice,
                changeRate,
                volume
        );
    }

    private StockDetailResponse.HoldingResponse toHolding(Holding h, long currentPrice) {
        long quantity = h.getQuantity();
        long averagePrice = h.getAveragePrice();
        long cost = quantity * averagePrice;
        long evaluationAmount = quantity * currentPrice;
        long evaluationPnl = evaluationAmount - cost;
        BigDecimal returnRate = Percentages.percent(evaluationPnl, cost);

        return new StockDetailResponse.HoldingResponse(
                quantity, averagePrice, evaluationAmount, evaluationPnl, returnRate);
    }
}
