package com.nhyh.joojoo.domain.ranking.writer;

import java.math.BigDecimal;

/**
 * 한 유저의 랭킹 산출 결과. 스케줄러가 계산해 {@link RankingSnapshotWriter}로 기록한다.
 *
 * @param userId         유저 ID
 * @param profit         누적 주식 손익금(원)
 * @param returnRate     누적 투자 수익률(%) (Time-Weighted Return)
 * @param profitRank     손익금 내림차순 순위(1 = 최고)
 * @param returnRateRank 수익률 내림차순 순위(1 = 최고)
 */
public record RankingEntry(
        Long userId,
        long profit,
        BigDecimal returnRate,
        int profitRank,
        int returnRateRank
) {
}
