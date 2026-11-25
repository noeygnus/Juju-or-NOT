package com.nhyh.joojoo.domain.portfolio.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 보유 자산 상세 조회 응답. 현재 보유(quantity &gt; 0) 종목 목록을 담는다.
 * 보유 종목이 없으면 holdings 는 빈 배열이다.
 *
 * @param holdings 현재 보유 종목 목록(평가금액 내림차순)
 */
public record HoldingListResponse(
        List<HoldingResponse> holdings
) {

    /**
     * 보유 종목 한 행. 매입 원가·평가금액·평가손익을 모두 함께 내려 화면에서 바로 표시할 수 있게 한다.
     * 필드 순서는 API 문서의 응답 예시와 맞춘다.
     *
     * @param stockId              종목 ID
     * @param name                 종목명
     * @param logoUrl              종목 로고 이미지 URL
     * @param quantity             현재 보유 수량
     * @param evaluationPnl        평가손익 (= evaluationAmount − purchaseAmount)
     * @param evaluationAmount     평가금액 (= quantity × currentPrice)
     * @param currentPrice         현재가
     * @param evaluationReturnRate 평균 매입단가 대비 현재 수익률(%)
     * @param purchaseAmount       총 매입금액 (= quantity × averagePrice)
     * @param averagePrice         평균 매입단가
     */
    public record HoldingResponse(
            Long stockId,
            String name,
            String logoUrl,
            long quantity,
            long evaluationPnl,
            long evaluationAmount,
            long currentPrice,
            BigDecimal evaluationReturnRate,
            long purchaseAmount,
            long averagePrice
    ) {
    }
}
