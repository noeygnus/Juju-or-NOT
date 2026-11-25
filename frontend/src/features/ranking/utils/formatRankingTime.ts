const KOREA_DATE_TIME_FORMATTER = new Intl.DateTimeFormat("ko-KR", {
    timeZone: "Asia/Seoul",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
});

// 장 마감 후에도 WS가 끊기기 전 마지막 값을 그대로 보여주므로(별도로 지우지 않음), 날짜가 없으면
// "오늘 기준"인지 어제/이전 값인지 구분이 안 된다 — 시:분뿐 아니라 월/일까지 같이 표시한다.
export function formatRankingTime(updatedAt: string): string {
    const parts = KOREA_DATE_TIME_FORMATTER.formatToParts(new Date(updatedAt));
    const get = (type: string) => parts.find((part) => part.type === type)?.value ?? "";
    return `${get("month")}/${get("day")} ${get("hour")}:${get("minute")}`;
}

const OPEN_HOUR = 9;
const CLOSE_HOUR = 18;

/**
 * 갱신 시각 REST 응답이 아직 없을 때 쓸 임시 기준 시각.
 * 장 시작 전(자정~09:00)에는 "지금"이 아니라 전날 마감(18:00) 시각을 기준으로 삼는다 —
 * 그 시점까지의 데이터가 실제로 최신이기 때문이다.
 */
export function fallbackUpdatedAtIso(): string {
    const now = new Date();
    const openMs = new Date(now).setHours(OPEN_HOUR, 0, 0, 0);
    if (now.getTime() >= openMs) return now.toISOString();

    const previousClose = new Date(now);
    previousClose.setDate(previousClose.getDate() - 1);
    previousClose.setHours(CLOSE_HOUR, 0, 0, 0);
    return previousClose.toISOString();
}
