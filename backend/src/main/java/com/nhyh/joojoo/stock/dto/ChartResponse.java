package com.nhyh.joojoo.stock.dto;

import java.time.OffsetDateTime;
import java.util.List;

/** 종목 차트 응답. candles는 time 오름차순. */
public record ChartResponse(List<Candle> candles) {

    /** 한 캔들. time은 게임 시각(+09:00 오프셋 포함, ISO-8601). */
    public record Candle(
            OffsetDateTime time,
            long open,
            long high,
            long low,
            long close,
            long volume
    ) {
    }
}
