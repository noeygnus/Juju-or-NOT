import { apiGet } from "../../stock/api/httpClient";

export interface DailyPnl {
    date: string; // YYYY-MM-DD
    amount: number;
}

interface CalendarResponseDto {
    month: string;
    days: { date: string; dailyPnl: number }[];
}

/**
 * `yearMonth`(YYYY-MM)의 날짜별 주식 투자 손익(게임 보상 제외)을 조회한다.
 * 스냅샷이 있는(거래일이 지난) 날만 내려오고, 백엔드가 일별 수익률은 제공하지 않아 금액만 다룬다.
 */
export async function getDailyPnl(yearMonth: string): Promise<DailyPnl[]> {
    const data = await apiGet<CalendarResponseDto>("/api/v1/portfolio/calendar", { month: yearMonth });
    return data.days.map((day) => ({ date: day.date, amount: day.dailyPnl }));
}
