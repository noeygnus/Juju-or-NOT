package com.nhyh.joojoo.domain.news.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 뉴스 이슈 상세 조회 응답.
 * 엔티티의 JSONB record(NewsSection/NewsArticle)를 직접 노출하지 않고 camelCase 전용 record로 매핑한다.
 */
public record NewsIssueDetailResponse(
        String issueId,
        int gameDayNo,
        LocalDate gameDate,
        int issueRank,
        String category,
        String title,
        String imageUrl,
        List<String> summaryPoints,
        List<SectionItem> sections,
        List<String> keywords,
        List<ArticleItem> articles) {

    public record SectionItem(
            int sectionOrder,
            String title,
            String content) {
    }

    public record ArticleItem(
            int articleRank,
            String displayTitle,
            String publisher,
            String publishedDate,
            String originalUrl) {
    }
}
