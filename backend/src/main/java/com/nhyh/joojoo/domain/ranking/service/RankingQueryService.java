package com.nhyh.joojoo.domain.ranking.service;

import com.nhyh.joojoo.domain.ranking.dto.RankingHistoryPeriod;
import com.nhyh.joojoo.domain.ranking.dto.RankingHistoryResponse;
import com.nhyh.joojoo.domain.ranking.dto.RankingHistoryResponse.HistoryPoint;
import com.nhyh.joojoo.domain.ranking.dto.RankingListResponse;
import com.nhyh.joojoo.domain.ranking.dto.RankingListResponse.RankingItemResponse;
import com.nhyh.joojoo.domain.ranking.dto.RankingPreviewResponse;
import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import com.nhyh.joojoo.domain.ranking.store.RankingStore;
import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 랭킹 조회. 스케줄러가 미리 적재한 스냅샷(RankingStore)을 정렬·페이징해 응답으로 조립한다.
 * 요청 때마다 성과를 재계산하지 않으므로 조회 비용이 낮다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RankingQueryService {

    private final RankingStore rankingStore;
    private final ActiveUserGuard activeUserGuard;
    private final GameClock gameClock;

    public RankingListResponse getRankings(Long userId, RankingType type, String nickname,
                                           int page, int size) {
        activeUserGuard.requireActive(userId);

        // 스냅샷이 아직 한 번도 만들어지지 않았으면(배포 직후 등) 준비 전으로 응답한다.
        if (!rankingStore.hasData()) {
            throw new CustomException(ErrorCode.RANKING_NOT_READY);
        }

        RankingStore.RankingPage slice = rankingStore.getRankings(type, nickname, page, size);
        List<RankingItemResponse> rankings = slice.rows().stream().map(this::toItem).toList();

        // 내 순위는 현재 페이지 포함 여부·검색 여부와 무관하게 항상 채운다(하단 고정 행). 스냅샷에 없으면 null.
        RankingItemResponse myRanking = rankingStore.getMyRanking(type, userId)
                .map(this::toItem)
                .orElse(null);

        return new RankingListResponse(
                rankings, myRanking,
                slice.page(), slice.size(), slice.totalPages(), slice.totalElements());
    }

    /**
     * 수익률 랭킹 미리보기(메인 화면). 누적 수익률(RETURN_RATE) 상위 limit명을 순위 오름차순으로 반환한다.
     * 게시판 조회와 동일한 스냅샷을 재사용하며, 대상이 없으면 빈 배열(오류 아님), 스냅샷 자체가 없으면 RANKING_NOT_READY.
     */
    public RankingPreviewResponse getReturnRatePreview(Long userId, int limit) {
        activeUserGuard.requireActive(userId);

        if (!rankingStore.hasData()) {
            throw new CustomException(ErrorCode.RANKING_NOT_READY);
        }

        RankingStore.RankingPage slice = rankingStore.getRankings(RankingType.RETURN_RATE, null, 0, limit);
        List<RankingPreviewResponse.Item> rankings = slice.rows().stream()
                .map(row -> new RankingPreviewResponse.Item(
                        row.rank(),
                        row.characterId(),
                        row.nickname(),
                        toDisplayRate(row.returnRate())))
                .toList();

        return new RankingPreviewResponse(rankings);
    }

    /**
     * 로그인 사용자의 날짜별 순위 변동을 조회한다(그래프용).
     * 오늘(현재 거래일)로부터 최근 period 일 구간의 스냅샷을 날짜 오름차순으로 반환하며,
     * 데이터가 없는 날짜는 채우지 않는다(기간 내 전무하면 빈 배열). 준비 전이어도 오류가 아니라 빈 배열.
     */
    public RankingHistoryResponse getMyHistory(Long userId, RankingType type, RankingHistoryPeriod period) {
        activeUserGuard.requireActive(userId);

        LocalDate to = gameClock.currentTradingDay();
        LocalDate from = to.minusDays(period.days() - 1L);

        List<HistoryPoint> history = rankingStore.getMyRankHistory(type, userId, from, to).stream()
                .map(point -> new HistoryPoint(point.date(), point.rank()))
                .toList();

        return new RankingHistoryResponse(history);
    }

    /** 저장값(수익률 소수 4자리)을 화면 표시용 2자리로 반올림해 응답 항목으로 변환한다. */
    private RankingItemResponse toItem(RankingStore.RankingRow row) {
        return new RankingItemResponse(
                row.rank(),
                row.characterId(),
                row.nickname(),
                row.profit(),
                toDisplayRate(row.returnRate()));
    }

    /** 저장된 수익률(소수 4자리)을 화면 표시용 2자리로 반올림한다. 게시판·미리보기가 공유한다. */
    private BigDecimal toDisplayRate(BigDecimal returnRate) {
        return returnRate.setScale(2, RoundingMode.HALF_UP);
    }
}
