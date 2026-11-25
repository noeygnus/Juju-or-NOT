package com.nhyh.joojoo.domain.ranking.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 수익률 랭킹 실시간 broadcast 페이로드(공유 토픽 {@code /topic/rankings/return-rate}).
 *
 * <p>1분 주기로 현재가 기준 전체 랭킹 보드를 통째로 내려준다. 프론트는 이 목록으로 게시판을 렌더하고
 * 페이징·닉네임 검색·내 순위는 클라이언트에서 파생한다. 최초 진입·새로고침은 REST({@code /api/v1/rankings})로 조회한다.
 *
 * @param asOf     이 스냅샷의 기준 시각(게임 시각)
 * @param rankings 수익률 순위 오름차순(1위 먼저)으로 정렬된 전체 보드
 */
public record RankingBroadcastResponse(OffsetDateTime asOf, List<Item> rankings) {

    /**
     * 랭킹 한 행. 수익률·손익 어느 기준으로도 정렬할 수 있도록 두 순위를 함께 담는다.
     *
     * @param characterId    캐릭터 식별자
     * @param nickname       닉네임
     * @param profit         누적 손익금(원)
     * @param returnRate     누적 수익률(%, 화면 표시용 소수 2자리)
     * @param profitRank     손익금 내림차순 순위(1 = 최고)
     * @param returnRateRank 수익률 내림차순 순위(1 = 최고)
     */
    public record Item(
            Long characterId,
            String nickname,
            long profit,
            BigDecimal returnRate,
            int profitRank,
            int returnRateRank
    ) {
    }
}
