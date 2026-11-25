/**
 * 콜백을 즉시 1회 실행하고, 이후 매 정시(0분 0초, 로컬 시각 기준)마다 반복 실행한다.
 * 백엔드 랭킹 스냅샷이 정시(cron `0 0 * * * *`)에만 갱신되므로, 그보다 자주 폴링할 필요가 없다.
 * 반환값을 호출하면 예약된 다음 실행을 취소한다.
 */
export function scheduleHourlyRefresh(callback: () => void): () => void {
    callback();

    let timeoutId: number;

    const scheduleNext = () => {
        const now = new Date();
        const nextHour = new Date(now);
        nextHour.setHours(now.getHours() + 1, 0, 0, 0);
        const delay = nextHour.getTime() - now.getTime();

        timeoutId = window.setTimeout(() => {
            callback();
            scheduleNext();
        }, delay);
    };

    scheduleNext();

    return () => window.clearTimeout(timeoutId);
}
