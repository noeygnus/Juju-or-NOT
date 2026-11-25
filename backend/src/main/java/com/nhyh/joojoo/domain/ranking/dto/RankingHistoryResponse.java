package com.nhyh.joojoo.domain.ranking.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 내 랭킹 변동 응답. 날짜별 순위만 담아 프론트 그래프에 바로 쓰인다.
 * 순위 스냅샷이 없는 날짜는 채우지 않으며, 기간 내 데이터가 없으면 history 는 빈 배열이다.
 *
 * @param history 조회 기간 내 (날짜, 순위) 목록. 날짜 오름차순.
 */
public record RankingHistoryResponse(List<HistoryPoint> history) {

    /**
     * @param date 랭킹 기준 날짜
     * @param rank 선택한 기준(PROFIT/RETURN_RATE)에 따른 해당 날짜 순위
     */
    public record HistoryPoint(LocalDate date, int rank) {
    }
}
