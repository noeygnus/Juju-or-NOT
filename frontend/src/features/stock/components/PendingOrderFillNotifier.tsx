import { useEffect } from "react";
import toast from "react-hot-toast";
import { trackEvent } from "../../../shared/lib/analytics";
import { getStockDetail } from "../api/stockDetail";
import { consumeTrackedPendingOrder, getPendingOrders, ORDER_REJECT_MESSAGES, subscribeOrderResults } from "../api/orders";

/**
 * 지정가 예약 주문은 접수 시점이 아니라 나중에(시세가 지정가에 도달할 때) 체결/거부되는데,
 * 그 시점엔 주문을 넣었던 `OrderForm`(특정 종목 화면)이 이미 언마운트돼 있을 수 있다.
 * 그래서 로그인 세션 동안 항상 마운트돼 있는 이 컴포넌트가 전역으로 `/user/queue/orders`를 구독해서
 * 예약 주문 건만 골라 토스트를 띄운다. 즉시체결(시장가) 주문은 `orders.ts`의 추적 목록에 없어서
 * `consumeTrackedPendingOrder`가 false를 반환하므로 자동으로 걸러지고, 기존 `OrderForm`의 로컬
 * 토스트와 중복되지 않는다.
 */
export function PendingOrderFillNotifier() {
    useEffect(() => {
        // 새로고침 직후처럼 이미 떠 있던 예약 주문도 추적 대상에 포함시키기 위한 시딩.
        getPendingOrders().catch(() => {});

        return subscribeOrderResults((event) => {
            if (!consumeTrackedPendingOrder(event.orderId)) return;

            const sideLabel = event.side === "BUY" ? "매수" : "매도";

            getStockDetail(event.stockId)
                .then((stock) => stock.name)
                .catch(() => "종목")
                .then((name) => {
                    if (event.status === "FILLED") {
                        trackEvent("reserved_order_filled", {
                            stock_id: event.stockId,
                            side: event.side,
                            quantity: event.quantity,
                            value: (event.executedPrice ?? 0) * event.quantity,
                            currency: "KRW",
                        });
                        toast.success(
                            <>
                                {name} {event.quantity}주를 {event.executedPrice?.toLocaleString()}원에
                                <br />
                                {sideLabel} 예약이 체결됐어요.
                            </>,
                        );
                    } else {
                        trackEvent("reserved_order_rejected", {
                            stock_id: event.stockId,
                            side: event.side,
                            reason: event.reason,
                        });
                        const reasonMessage = event.reason ? ORDER_REJECT_MESSAGES[event.reason] : "주문이 거부됐어요.";
                        toast.error(`${name} ${sideLabel} 예약이 거부됐어요. ${reasonMessage}`);
                    }
                });
        });
    }, []);

    return null;
}
