package com.nhyh.joojoo.domain.ranking.store;

import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 랭킹 읽기 모델을 조회하는 경계. 조회 API 는 이 인터페이스로만 랭킹을 읽는다.
 *
 * <p>지금은 RDB 구현({@code RankingSnapshotRdbStore})만 있지만, 이후 Redis Sorted Set 구현으로
 * 교체·병행할 수 있도록 저장 방식을 감춘다. 쓰기 측 RankingSnapshotWriter 와 짝을 이룬다.
 */
public interface RankingStore {

    /** 조회 가능한 랭킹 스냅샷이 하나라도 있는지. false 면 RANKING_NOT_READY 로 응답한다. */
    boolean hasData();

    /** 선택한 기준으로 정렬된 랭킹 한 페이지. nickname 이 있으면 부분 일치로 검색한다. */
    RankingPage getRankings(RankingType type, String nickname, int page, int size);

    /** 특정 유저의 순위. 스냅샷에 없으면 empty. (현재 페이지 포함 여부와 무관하게 내 순위 고정 행에 쓰인다) */
    Optional<RankingRow> getMyRanking(RankingType type, Long userId);

    /**
     * 특정 유저의 [from, to] 기간 날짜별 순위(선택 기준)를 날짜 오름차순으로 반환한다.
     * 스냅샷이 없는 날짜는 채우지 않으며, 기간 내 데이터가 없으면 빈 리스트.
     */
    List<RankHistoryPoint> getMyRankHistory(RankingType type, Long userId, LocalDate from, LocalDate to);

    /** 저장 방식과 무관한 랭킹 한 행. rank 는 선택한 기준에 따른 실제 순위다. */
    record RankingRow(int rank, Long characterId, String nickname, long profit, BigDecimal returnRate) {
    }

    /** 랭킹 한 페이지 + 페이지 메타. totalPages/totalElements 는 검색 결과 기준이다. */
    record RankingPage(List<RankingRow> rows, int page, int size, int totalPages, long totalElements) {
    }

    /** 날짜별 순위 한 점(변동 그래프용). rank 는 선택한 기준에 따른 순위다. */
    record RankHistoryPoint(LocalDate date, int rank) {
    }
}
