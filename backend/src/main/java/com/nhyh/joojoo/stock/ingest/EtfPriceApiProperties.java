package com.nhyh.joojoo.stock.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "krx.etf-price")
public record EtfPriceApiProperties(
    String baseUrl,
    String serviceKey
) {
}
