package com.nhyh.joojoo.domain.ranking.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 수익률 랭킹 미리보기 응답(메인 화면). 누적 수익률 상위 N명을 순위 오름차순으로 담는다.
 * 게시판 조회({@link RankingListResponse})와 달리 페이징·내 순위·손익 없이 미리보기 항목만 내려준다.
 */
public record RankingPreviewResponse(
        List<Item> rankings
) {

    /** 미리보기 랭킹 한 행. returnRate는 게임 시작 이후 누적 수익률(누적 손익 ÷ 원금, %). */
    public record Item(
            int rank,
            Long characterId,
            String nickname,
            BigDecimal returnRate
    ) {
    }
}
