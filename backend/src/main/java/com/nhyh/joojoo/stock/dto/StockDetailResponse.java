package com.nhyh.joojoo.stock.dto;

import java.math.BigDecimal;

public record StockDetailResponse(
        Long stockId,
        String name,
        String stockCode,
        long currentPrice,
        long changeAmount,       // 직전 15분 경계 종가 대비 변동 금액
        BigDecimal changeRate,   // 직전 15분 경계 종가 대비 등락률(%)
        long openPrice,
        long highPrice,
        long lowPrice,
        long volume,
        HoldingResponse holding  // 미보유 시 null
) {
    public record HoldingResponse(
            long quantity,
            long averagePrice,
            long evaluationAmount,
            long evaluationPnl,
            BigDecimal returnRate
    ) {
    }
}
