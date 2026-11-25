package com.nhyh.joojoo.stock.ingest.dto;

import java.util.List;

public record StockPriceResponse(Response response) {

    public record Response(Header header, Body body) {
    }

    public record Header(String resultCode, String resultMsg) {
    }

    public record Body(int numOfRows, int pageNo, int totalCount, Items items) {
    }

    public record Items(List<Item> item) {
    }

    public record Item(
            String basDt,    // 기준일자 yyyyMMdd
            String srtnCd,   // 단축코드 (예: 005930)
            String isinCd,   // ISIN
            String itmsNm,   // 종목명
            String mrktCtg,  // 시장구분 (KOSPI/KOSDAQ)
            String mkp,      // 시가
            String hipr,     // 고가
            String lopr,     // 저가
            String clpr,     // 종가
            String trqu      // 거래량
    ) {
    }
}
