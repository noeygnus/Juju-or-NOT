package com.nhyh.joojoo.domain.portfolio.controller;

import com.nhyh.joojoo.domain.portfolio.dto.AssetSummaryResponse;
import com.nhyh.joojoo.domain.portfolio.dto.CalendarResponse;
import com.nhyh.joojoo.domain.portfolio.dto.HoldingListResponse;
import com.nhyh.joojoo.domain.portfolio.dto.TransactionListResponse;
import com.nhyh.joojoo.domain.portfolio.service.PortfolioCalendarService;
import com.nhyh.joojoo.domain.portfolio.service.PortfolioQueryService;
import com.nhyh.joojoo.domain.portfolio.service.PortfolioSummaryService;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.response.ApiResponse;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/portfolio")
@RequiredArgsConstructor
public class PortfolioController {

    private static final int MAX_SIZE = 100;

    private final PortfolioQueryService portfolioQueryService;
    private final PortfolioCalendarService portfolioCalendarService;
    private final PortfolioSummaryService portfolioSummaryService;

    /**
     * 로그인 사용자의 보유 자산 상세를 조회한다(자산 페이지 '내 자산 현황' 탭).
     * 최초 현재가만 이 API로 내려주고, 이후 현재가 변화는 실시간 시세 WebSocket으로 갱신된다.
     */
    @GetMapping("/holdings")
    public ResponseEntity<ApiResponse<HoldingListResponse>> getHoldings(
            @CurrentUserId Long userId) {

        HoldingListResponse data = portfolioQueryService.getHoldings(userId);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "보유 자산 상세 조회에 성공했습니다.", data));
    }

    /**
     * 로그인 사용자의 자산 거래 내역(주식 매수·매도 및 게임 보상)을 조회한다.
     * date 가 없으면 전체 내역, 있으면 해당 게임 날짜의 내역만 최신순으로 페이징한다.
     * (자산 페이지 전체 거래 내역 + 손익 캘린더 날짜 클릭 상세에 공통 사용)
     */
    @GetMapping("/transactions")
    public ResponseEntity<ApiResponse<TransactionListResponse>> getTransactions(
            @RequestParam(required = false) String date,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @CurrentUserId Long userId) {

        validatePaging(page, size);
        LocalDate parsedDate = parseDate(date);

        TransactionListResponse data = portfolioQueryService.getTransactions(userId, parsedDate, page, size);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "자산 거래 내역 조회에 성공했습니다.", data));
    }

    /**
     * 로그인 사용자의 자산 현황을 조회한다(메인·자산 화면 공통).
     * 최초 자산 상태만 이 API로 내려주고, 이후 장중 자산 변화는 /user/queue/portfolio 로 실시간 반영된다.
     */
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AssetSummaryResponse>> getSummary(
            @CurrentUserId Long userId) {

        AssetSummaryResponse data = portfolioSummaryService.getSummary(userId);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "내 자산 현황 조회에 성공했습니다.", data));
    }

    /**
     * 로그인 사용자의 지정 월 일별 손익 캘린더를 조회한다(자산 페이지 손익 캘린더).
     * dailyPnl 은 해당 거래일의 주식 투자 손익만 의미하며 게임 보상은 제외된다.
     */
    @GetMapping("/calendar")
    public ResponseEntity<ApiResponse<CalendarResponse>> getCalendar(
            @RequestParam(required = false) String month,
            @CurrentUserId Long userId) {

        YearMonth parsedMonth = parseMonth(month);

        CalendarResponse data = portfolioCalendarService.getCalendar(userId, parsedMonth);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "일별 손익 캘린더 조회에 성공했습니다.", data));
    }

    private void validatePaging(int page, int size) {
        if (page < 0) {
            throw new CustomException(ErrorCode.INVALID_PAGE);
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new CustomException(ErrorCode.INVALID_SIZE);
        }
    }

    /** date 미입력(null/공백)은 전체 조회 의미의 null 로, 형식 오류는 INVALID_DATE 로 변환한다. */
    private LocalDate parseDate(String date) {
        if (!StringUtils.hasText(date)) {
            return null;
        }
        try {
            return LocalDate.parse(date);
        } catch (DateTimeParseException e) {
            throw new CustomException(ErrorCode.INVALID_DATE);
        }
    }

    /** month(필수, YYYY-MM)를 파싱한다. 누락·공백·형식 오류는 모두 INVALID_MONTH 로 변환한다. */
    private YearMonth parseMonth(String month) {
        if (!StringUtils.hasText(month)) {
            throw new CustomException(ErrorCode.INVALID_MONTH);
        }
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException e) {
            throw new CustomException(ErrorCode.INVALID_MONTH);
        }
    }
}
