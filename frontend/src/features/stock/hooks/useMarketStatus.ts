import { useEffect, useRef, useState } from "react";
import { getMarketStatus, type MarketStatus } from "../api/marketStatus";

const POLL_INTERVAL_MS = 5000;
const TICK_INTERVAL_MS = 1000;

/**
 * 시장상태를 폴링(서버 재동기화)하고, 폴링 사이는 로컬에서 1초씩 보간(tick)한다.
 * 클라이언트가 독립적으로 시간을 계산하지 않고, 마지막으로 받은 서버값을 기준으로만 보정한다.
 */
export function useMarketStatus() {
    const [status, setStatus] = useState<MarketStatus | null>(null);
    const [displayNowMs, setDisplayNowMs] = useState<number | null>(null);
    const receivedAtRef = useRef(0);

    useEffect(() => {
        let cancelled = false;
        const poll = () => {
            getMarketStatus().then((next) => {
                if (cancelled) return;
                receivedAtRef.current = Date.now();
                setStatus(next);
                setDisplayNowMs(next.serverNowMs);
            });
        };
        poll();
        const pollId = setInterval(poll, POLL_INTERVAL_MS);
        return () => {
            cancelled = true;
            clearInterval(pollId);
        };
    }, []);

    useEffect(() => {
        if (!status) return;
        const tickId = setInterval(() => {
            setDisplayNowMs(status.serverNowMs + (Date.now() - receivedAtRef.current));
        }, TICK_INTERVAL_MS);
        return () => clearInterval(tickId);
    }, [status]);

    return { status, displayNowMs };
}
