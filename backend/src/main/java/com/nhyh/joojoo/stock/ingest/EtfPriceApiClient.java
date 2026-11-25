package com.nhyh.joojoo.stock.ingest;

import com.nhyh.joojoo.stock.ingest.dto.StockPriceResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * 금융위원회_증권상품시세정보(ETF 시세). 레버리지·인버스 등 ETF를 조회한다.
 * 주식과 base URL·오퍼레이션만 다르고 파라미터·응답 봉투는 동일해 {@link PriceFetcher}를 공유한다.
 */
@Component
public class EtfPriceApiClient implements PriceFetcher {

    private static final DateTimeFormatter BASIC_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final RestClient restClient;
    private final String serviceKey;

    public EtfPriceApiClient(EtfPriceApiProperties properties) {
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
                        .path("/getETFPriceInfo_V2")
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
