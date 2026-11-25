import { apiGet } from "../../stock/api/httpClient";

export interface Holding {
    stockId: number;
    name: string;
    logoUrl: string | null;
    quantity: number;
    evaluationPnl: number;
    evaluationAmount: number;
    currentPrice: number;
    evaluationReturnRate: number;
    purchaseAmount: number;
    averagePrice: number;
}

interface HoldingListResponseDto {
    holdings: Holding[];
}

/** 보유 수량 > 0 인 종목만 내려온다(평가금액 내림차순). */
export async function getHoldings(): Promise<Holding[]> {
    const data = await apiGet<HoldingListResponseDto>("/api/v1/portfolio/holdings");
    return data.holdings;
}
