package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.global.util.Percentages;
import java.math.BigDecimal;

/**
 * 종목의 현재 게임 시세 스냅샷(당일 요약 + 등락률 기준가).
 * baseline 은 직전 15분 경계 종가(장 첫 15분·직전 봉 없음이면 전일 종가)이며, 기준 봉이 전혀 없으면 null.
 */
public record GameQuote(
        long currentPrice,
        long open,
        long high,
        long low,
        long volume,
        Long baseline
) {

    /** 기준가(직전 15분 경계 종가) 대비 변동액. 기준 봉이 없으면(baseline=null) 0. */
    public long changeAmount() {
        return baseline != null ? currentPrice - baseline : 0;
    }

    /** 기준가(직전 15분 경계 종가) 대비 등락률(%). 기준 봉이 없으면(baseline=null) 0. */
    public BigDecimal changeRate() {
        return baseline != null ? Percentages.percent(changeAmount(), baseline) : BigDecimal.ZERO;
    }
}
