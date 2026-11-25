package com.nhyh.joojoo.domain.ranking.dto;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;

/**
 * 랭킹 정렬 기준.
 * <ul>
 *   <li>{@link #PROFIT} : 손익 금액 순위</li>
 *   <li>{@link #RETURN_RATE} : 수익률 순위</li>
 * </ul>
 *
 * <p>확장 여지(주석): "게임으로 번 코인 순위"(누적 코인 유입액 기준) 같은 기준을 여기 추가할 수 있으나 이번 범위 제외.
 */
public enum RankingType {

    PROFIT,
    RETURN_RATE;

    /** 쿼리 파라미터 문자열을 enum 으로 변환한다. 값이 없거나 미지원이면 INVALID_RANKING_TYPE. */
    public static RankingType from(String value) {
        if (value == null || value.isBlank()) {
            throw new CustomException(ErrorCode.INVALID_RANKING_TYPE);
        }
        try {
            return RankingType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CustomException(ErrorCode.INVALID_RANKING_TYPE);
        }
    }
}
