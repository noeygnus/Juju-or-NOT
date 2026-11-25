const PENDING_SESSION_STORAGE_KEY = "marketBriefing:pendingSession";

export function createBriefingSessionKey(gameDayNo: number, sessionNo: number): string {
    return `${gameDayNo}:${sessionNo}`;
}

/**
 * 실시간으로 새로 열린 걸 목격했지만 아직 "읽었어요" 처리를 안 한 세션 키. 없으면 null(모달을 띄우지 않는 상태).
 * 마운트 직후 받는 스냅샷(이미 진행 중인 장)은 여기 포함되지 않는다 — `MarketOpenAlert`가 실시간 전환을
 * 감지했을 때만 `markSessionPending`으로 채운다.
 */
export function getPendingSessionKey(): string | null {
    try {
        return window.localStorage.getItem(PENDING_SESSION_STORAGE_KEY);
    } catch {
        return null;
    }
}

/** 새 장이 열리는 순간을 실시간으로 감지했을 때 호출 — 이 세션을 "읽어야 할 것"으로 표시한다. */
export function markSessionPending(gameDayNo: number, sessionNo: number): string {
    const sessionKey = createBriefingSessionKey(gameDayNo, sessionNo);
    try {
        window.localStorage.setItem(PENDING_SESSION_STORAGE_KEY, sessionKey);
    } catch {
        // Storage access can be unavailable in restricted browser contexts. The current
        // page still treats the session as pending, while a later reload may lose the flag.
    }
    return sessionKey;
}

/** "읽었어요"(또는 뉴스 전체 보기) 처리 — pending 표시를 지운다. */
export function clearPendingSession(): void {
    try {
        window.localStorage.removeItem(PENDING_SESSION_STORAGE_KEY);
    } catch {
        // ignore
    }
}
