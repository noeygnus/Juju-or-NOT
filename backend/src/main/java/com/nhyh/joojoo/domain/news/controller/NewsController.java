package com.nhyh.joojoo.domain.news.controller;

import com.nhyh.joojoo.domain.news.dto.NewsIssueDetailResponse;
import com.nhyh.joojoo.domain.news.dto.NewsIssueListResponse;
import com.nhyh.joojoo.domain.news.service.NewsIssueQueryService;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/news")
@RequiredArgsConstructor
public class NewsController {

    private final NewsIssueQueryService newsIssueQueryService;

    @GetMapping("/issues")
    public ResponseEntity<ApiResponse<NewsIssueListResponse>> getIssues(
            @RequestParam(required = false) Integer sessionNo,
            @CurrentUserId Long userId) {
        NewsIssueListResponse data = newsIssueQueryService.getIssues(userId, sessionNo);
        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "이슈 목록 조회에 성공했습니다.", data));
    }

    @GetMapping("/issues/{issueId}")
    public ResponseEntity<ApiResponse<NewsIssueDetailResponse>> getIssueDetail(
            @PathVariable String issueId,
            @CurrentUserId Long userId) {
        NewsIssueDetailResponse data = newsIssueQueryService.getIssueDetail(userId, issueId);
        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "이슈 상세 조회에 성공했습니다.", data));
    }
}
