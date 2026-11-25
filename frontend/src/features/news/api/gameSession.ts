const OPEN_HOUR = 9;
const CLOSE_HOUR = 18;
export const TOTAL_SESSIONS = 36;
const SESSION_MINUTES = ((CLOSE_HOUR - OPEN_HOUR) * 60) / TOTAL_SESSIONS; // 15분/장

export interface GameSessionInfo {
    sessionNo: number;
    totalSessions: number;
    isMarketOpen: boolean;
    gameDateLabel: string;
    openLabel: string;
    closeLabel: string;
    nowLabel: string;
}

function pad(value: number): string {
    return String(value).padStart(2, "0");
}

/**
 * 게임 하루(09:00~18:00, 9시간)를 36개 "장"(15분 단위)으로 나눈 세션 정보를 조회한다.
 * 백엔드에 이 개념의 API가 아직 없어 더미로 응답한다 — 컴포넌트는 이 함수를 통해서만 시각 정보를
 * 얻고 직접 `new Date()`로 계산하지 않아서, 실 API 연동 시 이 파일만 교체하면 된다.
 */
export async function getCurrentSessionInfo(): Promise<GameSessionInfo> {
    const now = new Date();
    const openMs = new Date(now).setHours(OPEN_HOUR, 0, 0, 0);
    const closeMs = new Date(now).setHours(CLOSE_HOUR, 0, 0, 0);
    const nowMs = now.getTime();
    const isMarketOpen = nowMs >= openMs && nowMs < closeMs;
    const isBeforeOpen = nowMs < openMs;
    const sessionNo = isBeforeOpen
        ? 0
        : Math.min(
              TOTAL_SESSIONS,
              Math.floor((Math.min(nowMs, closeMs) - openMs) / 60000 / SESSION_MINUTES) + 1,
          );

    // 오늘 장이 열리기 전(자정~09:00)에는 "지금"이 아니라 전날 마감(18:00) 기준으로 보여준다.
    const referenceDate = new Date(now);
    if (isBeforeOpen) referenceDate.setDate(referenceDate.getDate() - 1);

    return {
        sessionNo,
        totalSessions: TOTAL_SESSIONS,
        isMarketOpen,
        gameDateLabel: referenceDate.toLocaleDateString("ko-KR", {
            year: "numeric",
            month: "long",
            day: "numeric",
            weekday: "short",
        }),
        openLabel: `${pad(OPEN_HOUR)}:00`,
        closeLabel: `${pad(CLOSE_HOUR)}:00`,
        nowLabel: isBeforeOpen ? `${pad(CLOSE_HOUR)}:00` : `${pad(now.getHours())}:${pad(now.getMinutes())}`,
    };
}

/** N번째 장이 시작하는 시각(HH:MM)을 계산한다. */
export function sessionStartLabel(sessionNo: number): string {
    const startMinuteOfDay = OPEN_HOUR * 60 + (sessionNo - 1) * SESSION_MINUTES;
    return `${pad(Math.floor(startMinuteOfDay / 60))}:${pad(startMinuteOfDay % 60)}`;
}
