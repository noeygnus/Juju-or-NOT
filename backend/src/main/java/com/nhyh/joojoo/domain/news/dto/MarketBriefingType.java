package com.nhyh.joojoo.domain.news.dto;

/** 시장 브리핑 웹소켓 이벤트 종류. */
public enum MarketBriefingType {
    MARKET_BRIEFING,     // 현재 장의 브리핑 정상 전달
    BRIEFING_NOT_FOUND,  // 현재 장에 해당하는 브리핑이 없음(누락일)
    MARKET_CLOSED        // 폐장 시간
}
