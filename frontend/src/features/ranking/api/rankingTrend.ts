import { apiGet } from "../../stock/api/httpClient";
import type { RankingSort } from "./investmentRanking";

export interface RankingTrendPoint {
    date: string;
    rank: number;
}

export type RankingHistoryPeriod = "7D" | "30D";

interface RankingHistoryResponseDto {
    history: { date: string; rank: number }[];
}

const RANKING_TYPE: Record<RankingSort, string> = {
    amount: "PROFIT",
    rate: "RETURN_RATE",
};

/** 로그인 사용자의 최근 N일(기본 7일) 랭킹 변동을 조회한다. 스냅샷 없는 날짜는 응답에서 빠진다. */
export async function getMyRankingTrend(
    sort: RankingSort,
    period: RankingHistoryPeriod = "7D",
): Promise<RankingTrendPoint[]> {
    const data = await apiGet<RankingHistoryResponseDto>("/api/v1/rankings/me/history", {
        type: RANKING_TYPE[sort],
        period,
    });
    return data.history;
}
