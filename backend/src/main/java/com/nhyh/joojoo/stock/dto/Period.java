package com.nhyh.joojoo.stock.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Set;

/** 차트 조회 기간과 그 기간에 허용되는 봉 단위. */
@Getter
@RequiredArgsConstructor
public enum Period {
    DAY(Set.of(Interval.MINUTE_1, Interval.MINUTE_3, Interval.MINUTE_15)),
    WEEK(Set.of(Interval.HOUR_1, Interval.DAY_1));

    private final Set<Interval> allowedIntervals;

    public boolean allows(Interval interval) {
        return allowedIntervals.contains(interval);
    }
}
