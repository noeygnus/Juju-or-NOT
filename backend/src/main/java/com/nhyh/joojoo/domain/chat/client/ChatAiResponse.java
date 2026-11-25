package com.nhyh.joojoo.domain.chat.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * AI 서버가 반환하는 대화 응답 바디.
 * 사용하지 않는 필드(route, sub_route, data, meta 등)는 매핑하지 않고 무시한다.
 * sources 는 뉴스 근거 객체 배열이며, DONE 의 source 문자열은 서버가 이를 정규화해 만든다.
 */
public record ChatAiResponse(
    String status,
    String answer,
    List<Source> sources
) {

    /**
     * 근거 1건. 출처명 필드가 라우트마다 달라 둘 다 매핑한다.
     * NEWS 라우트는 publisher, KNOWLEDGE 라우트는 source_name 을 사용한다.
     */
    public record Source(
        String publisher,
        @JsonProperty("source_name") String sourceName
    ) {

        /** 표시용 출처명: publisher(뉴스) 우선, 없으면 source_name(지식). */
        public String displayName() {
            if (publisher != null && !publisher.isBlank()) {
                return publisher;
            }
            return sourceName;
        }
    }
}
