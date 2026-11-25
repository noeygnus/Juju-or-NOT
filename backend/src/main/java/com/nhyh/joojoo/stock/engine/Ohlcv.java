package com.nhyh.joojoo.stock.engine;

/** 한 봉의 시·고·저·종가와 거래량. 시세 엔진의 base 입력(KRX 일봉)으로 사용. */
public record Ohlcv(long open, long high, long low, long close, long volume) {
}
