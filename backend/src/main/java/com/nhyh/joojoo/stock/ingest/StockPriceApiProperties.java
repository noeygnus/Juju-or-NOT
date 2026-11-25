package com.nhyh.joojoo.stock.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "krx.stock-price")
public record StockPriceApiProperties(
    String baseUrl,
    String serviceKey
) {
}
