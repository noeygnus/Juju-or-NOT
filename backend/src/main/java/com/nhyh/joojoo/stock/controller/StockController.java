package com.nhyh.joojoo.stock.controller;

import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.response.ApiResponse;
import com.nhyh.joojoo.stock.dto.ChartResponse;
import com.nhyh.joojoo.stock.dto.Interval;
import com.nhyh.joojoo.stock.dto.Period;
import com.nhyh.joojoo.stock.dto.StockDetailResponse;
import com.nhyh.joojoo.stock.dto.StockListResponse;
import com.nhyh.joojoo.stock.dto.StockRankingResponse;
import com.nhyh.joojoo.stock.service.StockChartService;
import com.nhyh.joojoo.stock.service.StockQueryService;
import com.nhyh.joojoo.stock.service.StockRankingService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stocks")
@RequiredArgsConstructor
public class StockController {

    private static final int MAX_SIZE = 100;

    private final StockQueryService stockQueryService;
    private final StockChartService stockChartService;
    private final StockRankingService stockRankingService;

    @GetMapping
    public ResponseEntity<ApiResponse<StockListResponse>> getStocks(
            @RequestParam(defaultValue = "ALL") String scope,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        validateScope(scope);
        validatePaging(page, size);

        StockListResponse data = stockQueryService.getStocks(keyword, page, size);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "종목 목록 조회에 성공했습니다.", data));
    }

    @GetMapping("/rankings")
    public ResponseEntity<ApiResponse<StockRankingResponse>> getRankings(
            @RequestParam(defaultValue = "5") int limit,
            @CurrentUserId Long userId) {

        validateLimit(limit);

        StockRankingResponse data = stockRankingService.getRankings(userId, limit);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "거래량 상위 종목 조회에 성공했습니다.", data));
    }

    @GetMapping("/{stockId}")
    public ResponseEntity<ApiResponse<StockDetailResponse>> getStockDetail(
            @PathVariable Long stockId,
            @CurrentUserId Long userId) {

        StockDetailResponse data = stockQueryService.getStockDetail(stockId, userId);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "종목 상세 조회에 성공했습니다.", data));
    }

    @GetMapping("/{stockId}/chart")
    public ResponseEntity<ApiResponse<ChartResponse>> getChart(
            @PathVariable Long stockId,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String interval) {

        Period p = parsePeriod(period);
        Interval iv = parseInterval(interval);
        if (!p.allows(iv)) {
            throw new CustomException(ErrorCode.INVALID_CHART_INTERVAL);
        }

        ChartResponse data = stockChartService.getChart(stockId, p, iv);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "종목 차트 조회에 성공했습니다.", data));
    }

    private Period parsePeriod(String value) {
        if (value == null) {
            throw new CustomException(ErrorCode.INVALID_PERIOD);
        }
        try {
            return Period.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CustomException(ErrorCode.INVALID_PERIOD);
        }
    }

    private Interval parseInterval(String value) {
        if (value == null) {
            throw new CustomException(ErrorCode.INVALID_INTERVAL);
        }
        try {
            return Interval.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CustomException(ErrorCode.INVALID_INTERVAL);
        }
    }

    private void validateScope(String scope) {
        if (!"ALL".equalsIgnoreCase(scope)) {
            throw new CustomException(ErrorCode.INVALID_SCOPE);
        }
    }

    private void validatePaging(int page, int size) {
        if (page < 0) {
            throw new CustomException(ErrorCode.INVALID_PAGE);
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new CustomException(ErrorCode.INVALID_SIZE);
        }
    }

    private void validateLimit(int limit) {
        if (limit < 1 || limit > MAX_SIZE) {
            throw new CustomException(ErrorCode.INVALID_LIMIT);
        }
    }
}
