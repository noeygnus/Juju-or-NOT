package com.nhyh.joojoo.domain.portfolio.dto;

import java.math.BigDecimal;

/**
 * 내 자산 현황 조회 응답(메인·자산 화면 공통).
 *
 * <p>게임 보상은 실제 투자 가능한 현금이므로 {@code totalAsset}/{@code availableCash}에는 포함하지만,
 * 투자 성과가 아니므로 주식 평가손익({@code stockPnl}/{@code stockReturnRate})에는 영향을 주지 않는다
 * (보유 주식 평가액−매입액만 반영). 반면 누적 성과({@code totalPnl}/{@code totalReturnRate})는
 * 랭킹과 동일하게 총자산 − 누적 유입원금으로 산정하므로 매도 실현손익·현금·보상까지 모두 반영된다.
 *
 * @param totalAsset      매수 가능 금액 + 보유 주식 평가금액
 * @param stockPnl        현재 보유 주식의 총 미실현 평가손익(평가액 − 매입액). 홈·프로필 '평가 손익'용
 * @param stockReturnRate 보유 주식의 총 매입금액 대비 평가수익률(%). 전체 자산 대비 아님
 * @param availableCash   현재 주식 매수에 사용할 수 있는 금액(현금 잔액)
 * @param totalPnl        게임 시작 이후 누적 손익 = 총자산 − 누적 유입원금. 랭킹 수익금액과 동일. 자산현황 '총 손익'용
 * @param totalReturnRate 누적 수익률(%) = 누적 손익 ÷ 원금(누적 유입액). 랭킹 수익률과 동일(2자리 반올림)
 */
public record AssetSummaryResponse(
        long totalAsset,
        long stockPnl,
        BigDecimal stockReturnRate,
        long availableCash,
        long totalPnl,
        BigDecimal totalReturnRate
) {
}
