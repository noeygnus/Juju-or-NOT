package com.nhyh.joojoo.domain.chat.client;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;

/**
 * AI 서버로 보내는 대화 요청 바디.
 * game_date/market_status 는 서버가 사용자의 현재 모의투자 게임 시점을 기준으로 채운다.
 */
public record ChatAiRequest(
    String query,
    @JsonProperty("game_date") LocalDate gameDate,
    @JsonProperty("market_status") String marketStatus
) {
}
