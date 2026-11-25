package com.nhyh.joojoo.domain.news.entity;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 이슈 본문 섹션. news_issues.sections(JSONB) 배열의 한 원소로 저장된다.
 * JSON 키는 원본(snake_case)을 그대로 유지하므로 @JsonProperty 로 매핑한다.
 */
public record NewsSection(
        @JsonProperty("section_order") int sectionOrder,
        String title,
        String content
) {
}
