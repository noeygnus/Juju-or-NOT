package com.nhyh.joojoo.domain.news.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 시장 브리핑 웹소켓 메시지. 구독 스냅샷과 15분 주기 브로드캐스트가 공유한다.
 * {@code data}는 MARKET_CLOSED 일 때 null 이다.
 */
public record MarketBriefingEvent(
        MarketBriefingType type,
        Instant sentAt,
        Data data
) {

    /** 브리핑 본문. gameDate/oneLineSummary/issues 는 BRIEFING_NOT_FOUND 일 때 비어 있다. */
    public record Data(
            int gameDayNo,
            int sessionNo,
            LocalDate gameDate,
            String oneLineSummary,
            List<IssuePayload> issues
    ) {
    }

    /** 이슈 요약(제목 + 키워드). keywords 는 원본 순서를 유지한다. */
    public record IssuePayload(
            int issueRank,
            String title,
            List<String> keywords
    ) {
    }

    public static MarketBriefingEvent briefing(int gameDayNo, int sessionNo, LocalDate gameDate,
                                               String oneLineSummary, List<IssuePayload> issues) {
        return new MarketBriefingEvent(MarketBriefingType.MARKET_BRIEFING, Instant.now(),
                new Data(gameDayNo, sessionNo, gameDate, oneLineSummary, issues));
    }

    public static MarketBriefingEvent notFound(int gameDayNo, int sessionNo) {
        return new MarketBriefingEvent(MarketBriefingType.BRIEFING_NOT_FOUND, Instant.now(),
                new Data(gameDayNo, sessionNo, null, null, List.of()));
    }

    public static MarketBriefingEvent closed() {
        return new MarketBriefingEvent(MarketBriefingType.MARKET_CLOSED, Instant.now(), null);
    }
}
