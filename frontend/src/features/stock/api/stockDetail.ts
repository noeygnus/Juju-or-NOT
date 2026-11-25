import { apiGet } from "./httpClient";

export interface StockHolding {
    quantity: number;
    averagePrice: number;
    evaluationAmount: number;
    evaluationPnl: number;
    returnRate: number;
}

export interface StockDetail {
    stockId: number;
    name: string;
    stockCode: string;
    price: number;
    changeAmount: number;
    changePercent: number;
    openPrice: number;
    highPrice: number;
    lowPrice: number;
    volume: number;
    holding: StockHolding | null;
}

interface StockDetailResponseDto {
    stockId: number;
    name: string;
    stockCode: string;
    currentPrice: number;
    changeAmount: number;
    changeRate: number;
    openPrice: number;
    highPrice: number;
    lowPrice: number;
    volume: number;
    holding: {
        quantity: number;
        averagePrice: number;
        evaluationAmount: number;
        evaluationPnl: number;
        returnRate: number;
    } | null;
}

export async function getStockDetail(stockId: number): Promise<StockDetail> {
    const data = await apiGet<StockDetailResponseDto>(`/api/v1/stocks/${stockId}`);
    return {
        stockId: data.stockId,
        name: data.name,
        stockCode: data.stockCode,
        price: data.currentPrice,
        changeAmount: data.changeAmount,
        changePercent: data.changeRate,
        openPrice: data.openPrice,
        highPrice: data.highPrice,
        lowPrice: data.lowPrice,
        volume: data.volume,
        holding: data.holding,
    };
}

export type ChartPeriod = "day" | "week";
/** 0 = 일봉(DAY_1). 백엔드 Interval.bucketMinutes와 동일한 값 체계. */
export type ChartInterval = 1 | 3 | 15 | 60 | 0;

export interface StockChartPoint {
    time: number; // UTCTimestamp (unix seconds), lightweight-charts 포맷
    open: number;
    high: number;
    low: number;
    close: number;
    volume: number;
}

interface ChartResponseDto {
    candles: {
        time: string; // ISO-8601 offset datetime
        open: number;
        high: number;
        low: number;
        close: number;
        volume: number;
    }[];
}

const INTERVAL_ENUM: Record<ChartInterval, string> = {
    1: "MINUTE_1",
    3: "MINUTE_3",
    15: "MINUTE_15",
    60: "HOUR_1",
    0: "DAY_1",
};

/** 종목 차트를 조회한다. `period`(DAY/WEEK)마다 백엔드가 허용하는 `interval`이 다르다(`Period.allows()` 참고). */
export async function getStockChart(
    stockId: number,
    period: ChartPeriod,
    interval: ChartInterval,
): Promise<StockChartPoint[]> {
    const query = {
        period: period === "day" ? "DAY" : "WEEK",
        interval: INTERVAL_ENUM[interval],
    };

    const data = await apiGet<ChartResponseDto>(`/api/v1/stocks/${stockId}/chart`, query);

    return data.candles.map((candle) => ({
        time: Math.floor(new Date(candle.time).getTime() / 1000),
        open: candle.open,
        high: candle.high,
        low: candle.low,
        close: candle.close,
        volume: candle.volume,
    }));
}
