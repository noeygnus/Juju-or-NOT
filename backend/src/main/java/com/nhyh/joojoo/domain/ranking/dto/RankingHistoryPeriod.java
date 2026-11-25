package com.nhyh.joojoo.domain.ranking.dto;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;

/**
 * 내 랭킹 변동 조회 기간. 오늘(현재 거래일)로부터 최근 N일을 조회한다.
 * 초기 지원: 7D(7일), 30D(30일). 기본값은 7D.
 */
public enum RankingHistoryPeriod {

    SEVEN_DAYS("7D", 7),
    THIRTY_DAYS("30D", 30);

    private final String code;
    private final int days;

    RankingHistoryPeriod(String code, int days) {
        this.code = code;
        this.days = days;
    }

    /** 조회 일수(오늘 포함). */
    public int days() {
        return days;
    }

    /** 쿼리 파라미터 문자열을 enum 으로 변환한다. 값이 없거나 미지원이면 INVALID_PERIOD. */
    public static RankingHistoryPeriod from(String value) {
        if (value == null || value.isBlank()) {
            throw new CustomException(ErrorCode.INVALID_PERIOD);
        }
        for (RankingHistoryPeriod period : values()) {
            if (period.code.equalsIgnoreCase(value.trim())) {
                return period;
            }
        }
        throw new CustomException(ErrorCode.INVALID_PERIOD);
    }
}
