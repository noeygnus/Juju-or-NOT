package com.nhyh.joojoo.domain.ranking.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 랭킹 조회 응답. 목록 + 내 순위 고정 행 + 페이지 정보로 구성된다.
 *
 * @param rankings      현재 페이지의 랭킹 목록(선택한 type 기준 정렬)
 * @param myRanking     로그인 사용자의 순위(현재 페이지 포함 여부와 무관하게 항상 채운다. 스냅샷에 없으면 null)
 * @param page          현재 페이지 번호
 * @param size          페이지당 사용자 수
 * @param totalPages    전체 페이지 수(닉네임 검색 시 검색 결과 기준)
 * @param totalElements 전체 결과 사용자 수(닉네임 검색 시 검색 결과 기준)
 */
public record RankingListResponse(
        List<RankingItemResponse> rankings,
        RankingItemResponse myRanking,
        int page,
        int size,
        int totalPages,
        long totalElements
) {

    /**
     * 랭킹 한 행. 목록 항목과 내 순위(myRanking)에 공통으로 쓰인다.
     * profit/returnRate 는 정렬 기준과 무관하게 항상 함께 내려, 화면에서 둘 다 표시할 수 있게 한다.
     */
    public record RankingItemResponse(
            int rank,
            Long characterId,
            String nickname,
            long profit,
            BigDecimal returnRate
    ) {
    }
}
