package com.nhyh.joojoo.domain.news.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 뉴스 이슈 목록 조회 응답.
 * gameDate/issues 는 역산된 gameDayNo 의 브리핑이 없으면 각각 null / 빈 배열이다.
 */
public record NewsIssueListResponse(
        int sessionNo,
        int currentSessionNo,
        int gameDayNo,
        LocalDate gameDate,
        List<IssueItem> issues) {

    public record IssueItem(
            String issueId,
            int issueRank,
            String title,
            String imageUrl,
            List<String> keywords) {
    }
}
