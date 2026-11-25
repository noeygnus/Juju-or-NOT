package com.nhyh.joojoo.stock.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 차트 봉 단위. bucketMinutes = 한 봉의 분 길이(0 = 게임 거래일 전체 = 일봉). */
@Getter
@RequiredArgsConstructor
public enum Interval {
    MINUTE_1(1),
    MINUTE_3(3),
    MINUTE_15(15),
    HOUR_1(60),
    DAY_1(0);

    private final int bucketMinutes;

    public boolean isWholeDay() {
        return bucketMinutes == 0;
    }
}
