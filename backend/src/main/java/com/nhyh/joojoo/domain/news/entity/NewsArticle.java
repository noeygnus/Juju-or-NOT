package com.nhyh.joojoo.domain.news.entity;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 이슈 근거 기사. news_issues.articles(JSONB) 배열의 한 원소로 저장된다.
 * JSON 키는 원본(snake_case)을 그대로 유지하므로 @JsonProperty 로 매핑한다.
 * published_date 는 JSON 문자열("2021-12-30") 그대로 보관한다.
 */
public record NewsArticle(
        @JsonProperty("article_rank") int articleRank,
        @JsonProperty("news_id") String newsId,
        String publisher,
        @JsonProperty("published_date") String publishedDate,
        @JsonProperty("display_title") String displayTitle,
        @JsonProperty("original_url") String originalUrl,
        @JsonProperty("content_source") String contentSource
) {
}
