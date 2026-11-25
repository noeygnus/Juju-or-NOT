import { useEffect, useState } from "react";
import { getAssetSummary, type AssetSummary } from "../../assets/api/portfolio";
import { subscribeOrderResults, subscribePortfolioUpdates } from "../api/orders";

/**
 * 내 자산 현황을 조회하고, 갱신 신호(주문 체결 또는 자산 현황 변동)가 오면 다시 조회해 최신 상태로 갱신한다.
 * 지정가 예약 접수/취소/만료처럼 체결 이벤트 없이 주문가능금액만 바뀌는 경우는 `/user/queue/portfolio`로 온다.
 */
export function useAssetSummary() {
    const [summary, setSummary] = useState<AssetSummary | null>(null);
    const [error, setError] = useState<unknown>(null);

    useEffect(() => {
        let cancelled = false;
        const refresh = () => {
            getAssetSummary()
                .then((next) => {
                    if (!cancelled) {
                        setSummary(next);
                        setError(null);
                    }
                })
                .catch((err: unknown) => {
                    if (!cancelled) {
                        console.error("자산 현황 조회 실패", err);
                        setError(err);
                    }
                });
        };

        refresh();
        const unsubscribeOrders = subscribeOrderResults((event) => {
            if (event.status === "FILLED") refresh();
        });
        const unsubscribePortfolio = subscribePortfolioUpdates(refresh);

        return () => {
            cancelled = true;
            unsubscribeOrders();
            unsubscribePortfolio();
        };
    }, []);

    return { summary, error };
}
