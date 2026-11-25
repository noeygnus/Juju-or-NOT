package com.nhyh.joojoo.stock.ingest;

import com.nhyh.joojoo.stock.ingest.dto.StockPriceResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Component
public class StockPriceApiClient implements PriceFetcher {

    private static final DateTimeFormatter BASIC_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final RestClient restClient;
    private final String serviceKey;

    public StockPriceApiClient(StockPriceApiProperties properties) {
        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .build();
        this.serviceKey = properties.serviceKey();
    }

    @Override
    public StockPriceResponse fetch(String srtnCd, LocalDate beginBasDt, LocalDate endBasDt,
                                    int pageNo, int numOfRows) {
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/getStockPriceInfo_V2")
                        .queryParam("serviceKey", serviceKey)
                        .queryParam("resultType", "json")
                        .queryParam("numOfRows", numOfRows)
                        .queryParam("pageNo", pageNo)
                        .queryParam("beginBasDt", beginBasDt.format(BASIC_DATE))
                        .queryParam("endBasDt", endBasDt.format(BASIC_DATE))
                        .queryParam("likeSrtnCd", srtnCd)
                        .build())
                .retrieve()
                .body(StockPriceResponse.class);
    }
}
