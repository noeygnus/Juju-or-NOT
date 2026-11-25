import { apiGet } from "../../stock/api/httpClient";

/** `/api/v1/portfolio/summary` response shared by the home and assets screens. */
export interface AssetSummary {
    totalAsset: number;
    /** 현재 보유 주식의 평가손익(평가액 − 매입액). 홈·프로필 '평가 손익'용. */
    stockPnl: number;
    /** 보유 주식 매입금액 대비 평가수익률(%). */
    stockReturnRate: number;
    availableCash: number;
    /** 누적 손익 = 총자산 − 누적 유입원금. 랭킹 수익금액과 동일. 자산현황 '총 손익'용. */
    totalPnl: number;
    /** 누적 수익률(%). 랭킹 수익률과 동일. 자산현황 '총 수익률'용. */
    totalReturnRate: number;
}

export function getAssetSummary(): Promise<AssetSummary> {
    return apiGet<AssetSummary>("/api/v1/portfolio/summary");
}
