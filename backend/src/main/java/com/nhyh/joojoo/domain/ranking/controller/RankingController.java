package com.nhyh.joojoo.domain.ranking.controller;

import com.nhyh.joojoo.domain.ranking.dto.RankingHistoryPeriod;
import com.nhyh.joojoo.domain.ranking.dto.RankingHistoryResponse;
import com.nhyh.joojoo.domain.ranking.dto.RankingListResponse;
import com.nhyh.joojoo.domain.ranking.dto.RankingPreviewResponse;
import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import com.nhyh.joojoo.domain.ranking.service.RankingQueryService;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/rankings")
@RequiredArgsConstructor
public class RankingController {

    private static final int MAX_SIZE = 100;

    private final RankingQueryService rankingQueryService;

    /**
     * 수익 랭킹을 조회한다. type(PROFIT/RETURN_RATE) 기준으로 정렬하며, nickname 으로 검색할 수 있다.
     * 응답에는 현재 페이지 목록과 로그인 사용자의 순위(myRanking)를 함께 담는다.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<RankingListResponse>> getRankings(
            @RequestParam String type,
            @RequestParam(required = false) String nickname,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @CurrentUserId Long userId) {

        RankingType rankingType = RankingType.from(type);
        validatePaging(page, size);

        RankingListResponse data = rankingQueryService.getRankings(userId, rankingType, nickname, page, size);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "랭킹 조회에 성공했습니다.", data));
    }

    /**
     * 수익률 랭킹 미리보기를 조회한다(메인 화면). 누적 수익률 상위 limit명만 순위 오름차순으로 반환한다.
     * 게시판 조회(GET /api/v1/rankings)와 달리 type 없이 RETURN_RATE 고정, 페이징·내 순위 없이 미리보기 항목만 내려준다.
     */
    @GetMapping("/top")
    public ResponseEntity<ApiResponse<RankingPreviewResponse>> getTopRankings(
            @RequestParam(defaultValue = "5") int limit,
            @CurrentUserId Long userId) {

        validateLimit(limit);

        RankingPreviewResponse data = rankingQueryService.getReturnRatePreview(userId, limit);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "수익률 랭킹 조회에 성공했습니다.", data));
    }

    /**
     * 로그인 사용자의 날짜별 랭킹 변동을 조회한다. type(PROFIT/RETURN_RATE) 기준, period(7D/30D, 기본 7D)만큼.
     * 그래프용이라 순위(date, rank)만 반환하며, 데이터가 없으면 빈 배열이다.
     */
    @GetMapping("/me/history")
    public ResponseEntity<ApiResponse<RankingHistoryResponse>> getMyHistory(
            @RequestParam String type,
            @RequestParam(defaultValue = "7D") String period,
            @CurrentUserId Long userId) {

        RankingType rankingType = RankingType.from(type);
        RankingHistoryPeriod historyPeriod = RankingHistoryPeriod.from(period);

        RankingHistoryResponse data = rankingQueryService.getMyHistory(userId, rankingType, historyPeriod);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "랭킹 변동 조회에 성공했습니다.", data));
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
