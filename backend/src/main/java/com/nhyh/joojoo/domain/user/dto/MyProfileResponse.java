package com.nhyh.joojoo.domain.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * 내 프로필 조회 응답. 사용자의 기본 정보와 자산·투자 성과를 함께 담는다.
 *
 * <p>총자산·총 주식 손익·총 주식 수익률은 랭킹 적재와 동일한 계산기를 쓰는
 * {@code PortfolioSummaryService} 결과를 사용하고, 손익 기준 순위는 랭킹 스냅샷에서 조회한다.
 * 손실인 경우 손익·수익률은 음수로 내려간다. 금액은 원 단위, 수익률은 백분율 단위다.
 */
public record MyProfileResponse(

        @Schema(description = "사용자가 선택한 캐릭터 ID", example = "3")
        Long characterId,

        @Schema(description = "사용자 닉네임", example = "주주")
        String nickname,

        @Schema(description = "소셜 로그인 계정의 이메일", example = "joojoo@example.com")
        String email,

        @Schema(description = "서비스 가입 일시(UTC)", example = "2026-09-03T01:00:00Z")
        Instant joinedAt,

        @Schema(description = "보유 현금과 투자 자산 가치를 반영한 총자산(원)", example = "10500000")
        long totalAssets,

        @Schema(description = "총 주식 손익 기준 현재 순위. 랭킹 스냅샷이 없으면 null", example = "27")
        Integer profitLossRank,

        @Schema(description = "실현손익과 평가손익을 포함한 총 주식 손익(원). 손실이면 음수", example = "500000")
        long totalStockProfitLoss,

        @Schema(description = "총 주식 수익률(%). 손실이면 음수", example = "5.0")
        BigDecimal totalStockReturnRate
) {
}
