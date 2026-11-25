export interface MarketStatus {
    tradeDateLabel: string;
    isOpen: boolean;
    openMs: number;
    closeMs: number;
    serverNowMs: number;
}

function todayAt(hours: number, minutes: number): number {
    const date = new Date();
    date.setHours(hours, minutes, 0, 0);
    return date.getTime();
}

/**
 * 백엔드에 시장상태 API가 아직 없어 더미로 응답한다.
 * 실 API 연동 시에도 "서버가 알려주는 시각을 기준으로 클라이언트가 보간"하는 형태는 유지한다
 * (클라이언트가 독립적으로 거래일/시장 상태를 계산하지 않음).
 */
export async function getMarketStatus(): Promise<MarketStatus> {
    const now = new Date();
    const openMs = todayAt(9, 0);
    const closeMs = todayAt(18, 0);
    const nowMs = now.getTime();
    const isOpen = nowMs >= openMs && nowMs < closeMs;

    return {
        tradeDateLabel: now.toLocaleDateString("ko-KR", {
            year: "numeric",
            month: "long",
            day: "numeric",
            weekday: "short",
        }),
        isOpen,
        openMs,
        closeMs,
        serverNowMs: nowMs,
    };
}
