package com.nhyh.joojoo.domain.ranking.service;

import java.math.BigDecimal;

/**
 * 한 유저의 투자 성과 계산 결과. 랭킹 적재와 자산 현황 조회가 공유한다.
 *
 * @param totalAsset       현재 총자산(현금 + 보유주식 평가액)
 * @param dailyPnl         현재 거래일의 순수 주식 손익(코인 유입 제외)
 * @param dailyReturnRate  현재 거래일의 수익률(당일 손익 ÷ 당일 원금, %). 현재 미표시·이력 보관용
 * @param totalPnl         게임 시작 이후 누적 주식 손익 = totalAsset − 누적 유입액
 * @param totalReturnRate  누적 수익률 = 누적 손익 ÷ 원금(누적 유입액), % (수익금과 부호 일치)
 */
public record UserPerformance(
        long totalAsset,
        long dailyPnl,
        BigDecimal dailyReturnRate,
        long totalPnl,
        BigDecimal totalReturnRate
) {
}
