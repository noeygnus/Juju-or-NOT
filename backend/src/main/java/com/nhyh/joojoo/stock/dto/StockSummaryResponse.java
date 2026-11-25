package com.nhyh.joojoo.stock.dto;

import java.math.BigDecimal;

public record StockSummaryResponse(
        Long stockId,
        String logoUrl,
        String name,
        long currentPrice,
        BigDecimal changeRate,   // 직전 15분 경계 종가 대비 등락률(%)
        long volume
) {
}
