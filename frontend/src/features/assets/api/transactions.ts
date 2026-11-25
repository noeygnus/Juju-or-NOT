import { apiGet } from "../../stock/api/httpClient";

export type TransactionType = "BUY" | "SELL" | "GAME_REWARD";

export interface Transaction {
    transactionId: string;
    type: TransactionType;
    occurredAt: string; // ISO-8601 (+09:00 오프셋)
    stockId: number | null;
    stockName: string | null;
    executedPrice: number | null;
    quantity: number | null;
    transactionAmount: number | null;
    rewardAmount: number | null;
}

interface TransactionListResponseDto {
    transactions: Transaction[];
    page: number;
    size: number;
    totalPages: number;
    totalElements: number;
}

/**
 * 자산 거래 내역을 조회한다. `date`(YYYY-MM-DD)를 지정하면 해당 날짜만, 없으면 전체 내역을
 * 최신순으로 가져온다. `size`는 백엔드 MAX_SIZE(100)를 넘길 수 없다.
 */
export async function getTransactions(params: { date?: string; page?: number; size?: number } = {}): Promise<Transaction[]> {
    const data = await apiGet<TransactionListResponseDto>("/api/v1/portfolio/transactions", {
        date: params.date,
        page: params.page ?? 0,
        size: params.size ?? 100,
    });
    return data.transactions;
}
