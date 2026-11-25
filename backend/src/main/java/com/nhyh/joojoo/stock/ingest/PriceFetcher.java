package com.nhyh.joojoo.stock.ingest;

import com.nhyh.joojoo.stock.ingest.dto.StockPriceResponse;

import java.time.LocalDate;

/**
 * data.go.kr 시세 조회 추상화.
 * 주식(getStockPriceInfo)과 ETF(getETFPriceInfo)는 base URL·오퍼레이션만 다르고
 * 요청 파라미터·응답 봉투가 동일해, 같은 ingest 파이프라인을 공유한다.
 */
public interface PriceFetcher {

    StockPriceResponse fetch(String srtnCd, LocalDate beginBasDt, LocalDate endBasDt,
                             int pageNo, int numOfRows);
}
