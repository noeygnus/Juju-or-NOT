package com.nhyh.joojoo.stock.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 거래량 상위 종목 조회 응답. stocks는 당일 누적 거래량 내림차순.
 * asOf는 반환된 시세의 기준 시각(+09:00 오프셋 포함, ISO-8601).
 */
public record StockRankingResponse(
        OffsetDateTime asOf,
        List<Item> stocks
) {

    /** 랭킹 한 종목. changeRate는 직전 15분 경계 종가 대비 등락률(%). */
    public record Item(
            long stockId,
            String name,
            long currentPrice,
            BigDecimal changeRate
    ) {
    }
}
