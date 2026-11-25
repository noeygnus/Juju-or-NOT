package com.nhyh.joojoo.domain.portfolio.dto;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * 자산 거래 내역 조회 응답. 주식 체결(BUY/SELL)과 게임 보상(GAME_REWARD)을 시간 역순으로 합친 페이지.
 * 조회 결과가 없으면 transactions 는 빈 배열이고 totalPages/totalElements 는 0 이다.
 *
 * @param transactions  거래 내역 목록(발생 시각 내림차순)
 * @param page          현재 페이지 번호
 * @param size          페이지당 조회 개수
 * @param totalPages    전체 페이지 수(체결 + 보상 합산 기준)
 * @param totalElements 조회 조건에 해당하는 전체 내역 수
 */
public record TransactionListResponse(
        List<TransactionResponse> transactions,
        int page,
        int size,
        int totalPages,
        long totalElements
) {

    /**
     * 거래 내역 한 행. 주식 거래(BUY/SELL)와 게임 보상(GAME_REWARD)이 한 목록에 섞이므로,
     * 유형에 따라 해당 없는 필드는 null 로 내려간다.
     *
     * <p>주식 거래: stockId·stockName·executedPrice·quantity·transactionAmount 채움, rewardAmount=null.
     * <p>게임 보상: rewardAmount 채움, 나머지 거래 필드=null.
     *
     * @param transactionId     거래 내역 ID. 형식 "{TRADE|REWARD}-{원본 ID}" (소스별 ID 공간이 달라 목록 내 유일성 보장)
     * @param type              거래 유형 (BUY, SELL, GAME_REWARD)
     * @param occurredAt        체결 또는 보상 발생 시각 (KST, +09:00 오프셋)
     * @param stockId           거래 종목 ID (보상이면 null)
     * @param stockName         거래 종목명 (보상이면 null)
     * @param executedPrice     실제 체결 단가 (보상이면 null)
     * @param quantity          체결 수량 (보상이면 null)
     * @param transactionAmount 매수·매도 체결 총금액 = executedPrice × quantity (보상이면 null)
     * @param rewardAmount      게임을 통해 획득한 재화 (주식 거래면 null)
     */
    public record TransactionResponse(
            String transactionId,
            TransactionType type,
            OffsetDateTime occurredAt,
            Long stockId,
            String stockName,
            Long executedPrice,
            Long quantity,
            Long transactionAmount,
            Long rewardAmount
    ) {
    }
}
