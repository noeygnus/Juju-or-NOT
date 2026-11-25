package com.nhyh.joojoo.stock.ingest;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.LocalDate;
import java.util.List;

@ConfigurationProperties(prefix = "krx.backfill")
public record BackfillProperties(
        boolean enabled,
        LocalDate beginDate,
        LocalDate endDate,
        List<String> codes,
        List<String> etfCodes
) {
}
