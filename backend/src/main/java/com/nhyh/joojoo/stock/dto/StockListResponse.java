package com.nhyh.joojoo.stock.dto;

import java.util.List;

public record StockListResponse(
        List<StockSummaryResponse> stocks,
        int page,
        int size,
        int totalPages,
        long totalElements
) {
}
