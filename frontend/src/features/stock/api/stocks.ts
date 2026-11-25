import { apiGet } from "./httpClient";

export interface StockSummary {
    stockId: number;
    logoUrl: string | null;
    name: string;
    price: number;
    changePercent: number;
    volume: number;
}

interface StockSummaryDto {
    stockId: number;
    logoUrl: string | null;
    name: string;
    currentPrice: number;
    changeRate: number;
    volume: number;
}

interface StockListResponseDto {
    stocks: StockSummaryDto[];
    page: number;
    size: number;
    totalPages: number;
    totalElements: number;
}

function toStockSummary(dto: StockSummaryDto): StockSummary {
    return {
        stockId: dto.stockId,
        logoUrl: dto.logoUrl,
        name: dto.name,
        price: dto.currentPrice,
        changePercent: dto.changeRate,
        volume: dto.volume,
    };
}

/**
 * 전체 종목 목록을 조회한다. 백엔드에 정렬 파라미터가 없어(scope/keyword/page/size 뿐) 거래량·등락률
 * 정렬은 프론트에서 한다 — 한 번에 최대 조회 개수(백엔드 MAX_SIZE=100)만큼 가져온다.
 */
export async function getStocks(keyword?: string): Promise<StockSummary[]> {
    const data = await apiGet<StockListResponseDto>("/api/v1/stocks", {
        scope: "ALL",
        keyword,
        page: 0,
        size: 100,
    });
    return data.stocks.map(toStockSummary);
}
