package com.nhyh.joojoo.stock.engine;

import java.time.Instant;

/** 분 경계에서 확정된 1분봉. C4가 stock_prices에 저장한다. */
public record CompletedMinute(long stockId, Instant minuteStart, Ohlcv ohlcv) {
}
