import { useEffect, useRef, useState } from "react";
import toast from "react-hot-toast";
import { trackEvent } from "../../../shared/lib/analytics";
import type { StockHolding } from "../api/stockDetail";
import { ApiError } from "../api/httpClient";
import { ORDER_REJECT_MESSAGES, placeOrder, subscribeOrderResults, type OrderSide, type OrderType } from "../api/orders";
import { useMarketStatus } from "../hooks/useMarketStatus";
import { useAssetSummary } from "../hooks/useAssetSummary";
import "./OrderForm.css";

interface OrderFormProps {
    stockId: number;
    name: string;
    currentPrice: number;
    holding: StockHolding | null;
    onFilled?: () => void;
}

/** 체결 결과는 WebSocket으로만 오므로, 연결이 끊겨 이벤트가 영영 안 오면 폼이 계속 잠기는 걸 막기 위한 타임아웃. */
const ORDER_RESULT_TIMEOUT_MS = 15_000;

export function OrderForm({ stockId, name, currentPrice, holding, onFilled }: OrderFormProps) {
    const [side, setSide] = useState<OrderSide>("BUY");
    const [orderType, setOrderType] = useState<OrderType>("MARKET");
    const [quantity, setQuantity] = useState(0);
    const [limitPrice, setLimitPrice] = useState(currentPrice);
    const [submitting, setSubmitting] = useState(false);
    const [pendingOrderId, setPendingOrderId] = useState<string | null>(null);
    const [showClosedPopup, setShowClosedPopup] = useState(false);
    const pendingOrderRef = useRef<{ side: OrderSide; quantity: number } | null>(null);

    const { status: marketStatus } = useMarketStatus();
    const isMarketOpen = marketStatus?.isOpen ?? true;
    const { summary } = useAssetSummary();
    const availableCash = summary?.availableCash ?? 0;

    const effectivePrice = orderType === "LIMIT" ? limitPrice : currentPrice;
    const expectedAmount = effectivePrice * quantity;
    const canSell = (holding?.quantity ?? 0) > 0;
    // summary(자산 정보)가 아직 로딩 중(null)이면 availableCash=0으로 계산돼 수량이 0에 묶여버리므로,
    // 로딩 중에는 매수 수량을 자산 기준으로 클램프하지 않는다.
    const maxQuantity =
        side === "SELL"
            ? holding?.quantity ?? 0
            : summary === null
              ? Number.MAX_SAFE_INTEGER
              : effectivePrice > 0
                ? Math.floor(availableCash / effectivePrice)
                : 0;
    const canBuy = summary === null || expectedAmount <= availableCash;
    const canSubmit =
        quantity > 0 && (side === "SELL" ? canSell : canBuy) && (orderType === "MARKET" || limitPrice > 0);

    useEffect(() => {
        if (!pendingOrderId) return;

        const timeoutId = window.setTimeout(() => {
            setSubmitting(false);
            setPendingOrderId(null);
            pendingOrderRef.current = null;
            toast.error("체결 결과를 받지 못했어요. 네트워크 상태를 확인하고 다시 시도해주세요.");
        }, ORDER_RESULT_TIMEOUT_MS);

        const unsubscribe = subscribeOrderResults((event) => {
            if (event.orderId !== pendingOrderId) return;
            window.clearTimeout(timeoutId);

            setSubmitting(false);
            setPendingOrderId(null);
            const pendingOrder = pendingOrderRef.current;
            pendingOrderRef.current = null;
            const resultSide = pendingOrder?.side ?? side;

            if (event.status === "FILLED") {
                trackEvent("investment_completed", {
                    stock_id: stockId,
                    stock_name: name,
                    side: resultSide,
                    quantity: event.quantity,
                    value: (event.executedPrice ?? currentPrice) * event.quantity,
                    currency: "KRW",
                });
                const filledLine1 = `${name} ${event.quantity}주를 ${event.executedPrice?.toLocaleString()}원에`;
                const filledLine2 = `${resultSide === "BUY" ? "매수" : "매도"} 체결했어요.`;

                toast.success(
                    <>
                        {filledLine1}
                        <br />
                        {filledLine2}
                    </>,
                );
                setQuantity(0);
                onFilled?.();
            } else {
                trackEvent("investment_rejected", {
                    stock_id: stockId,
                    side: resultSide,
                    reason: event.reason,
                });
                const rejectMessage = event.reason ? ORDER_REJECT_MESSAGES[event.reason] : "주문이 거부됐어요.";
                toast.error(rejectMessage);
            }
        });

        return () => {
            window.clearTimeout(timeoutId);
            unsubscribe();
        };
    }, [pendingOrderId, stockId, name, side, currentPrice, onFilled]);

    const changeSide = (nextSide: OrderSide) => {
        setSide(nextSide);
        setQuantity(0);
    };

    const changeOrderType = (nextType: OrderType) => {
        setOrderType(nextType);
        setQuantity(0);
        setLimitPrice(currentPrice);
    };

    const adjustQuantity = (delta: number) => {
        setQuantity((current) => Math.max(0, Math.min(maxQuantity, current + delta)));
    };

    const handleSubmit = async () => {
        if (!isMarketOpen) {
            setShowClosedPopup(true);
            return;
        }

        trackEvent("investment_click", {
            stock_id: stockId,
            stock_name: name,
            side,
            order_type: orderType,
            quantity,
            valid_quantity: quantity > 0,
        });

        setSubmitting(true);
        try {
            const { orderId, status } = await placeOrder(stockId, side, quantity, {
                orderType,
                limitPrice: orderType === "LIMIT" ? limitPrice : undefined,
            });
            trackEvent("investment_order_submitted", {
                stock_id: stockId,
                stock_name: name,
                side,
                order_type: orderType,
                quantity,
                value: expectedAmount,
                currency: "KRW",
            });

            if (status === "PENDING") {
                setSubmitting(false);
                setQuantity(0);
                toast.success(
                    <>
                        예약 주문이 접수됐어요.
                        <br />
                        지정가에 도달하면 체결돼요.
                    </>,
                );
                return;
            }

            pendingOrderRef.current = { side, quantity };
            setPendingOrderId(orderId);
        } catch (err) {
            setSubmitting(false);
            const message = err instanceof ApiError ? err.message : "주문 접수에 실패했어요. 잠시 후 다시 시도해주세요.";
            toast.error(message);
        }
    };

    return (
        <section className="order-form" aria-label="간편 주문">
            <div className="order-form__header">
                <div className="order-form__order-type">
                    <span className="order-form__field-label">주문 유형</span>
                    <div className="order-form__radio-group">
                        <label className="order-form__radio">
                            <input
                                type="radio"
                                name="orderType"
                                checked={orderType === "MARKET"}
                                onChange={() => changeOrderType("MARKET")}
                                disabled={submitting}
                            />
                            시장가
                        </label>
                        <label className="order-form__radio">
                            <input
                                type="radio"
                                name="orderType"
                                checked={orderType === "LIMIT"}
                                onChange={() => changeOrderType("LIMIT")}
                                disabled={submitting}
                            />
                            지정가
                        </label>
                    </div>
                </div>

                <div className="order-form__side-tabs">
                    <button
                        type="button"
                        className={`order-form__side-tab order-form__side-tab--buy${side === "BUY" ? " is-active" : ""}`}
                        onClick={() => changeSide("BUY")}
                    >
                        매수
                    </button>
                    <button
                        type="button"
                        className={`order-form__side-tab order-form__side-tab--sell${side === "SELL" ? " is-active" : ""}`}
                        onClick={() => changeSide("SELL")}
                    >
                        매도
                    </button>
                </div>
            </div>

            <div className="order-form__grid">
                <div className="order-form__field">
                    <span className="order-form__field-label">주문 가격</span>
                    {orderType === "MARKET" ? (
                        <div className="order-form__stepper order-form__stepper--readonly">
                            <strong className="order-form__price-value">{currentPrice.toLocaleString()}원</strong>
                        </div>
                    ) : (
                        <div className="order-form__stepper">
                            <button
                                type="button"
                                onClick={() => setLimitPrice((current) => Math.max(1, current - 100))}
                                disabled={submitting}
                            >
                                -
                            </button>
                            <input
                                type="text"
                                inputMode="numeric"
                                className="order-form__price-input"
                                value={limitPrice.toLocaleString()}
                                disabled={submitting}
                                onChange={(event) => {
                                    const digitsOnly = event.target.value.replace(/[^0-9]/g, "");
                                    setLimitPrice(digitsOnly === "" ? 0 : Number(digitsOnly));
                                }}
                                aria-label="지정가"
                            />
                            <button
                                type="button"
                                onClick={() => setLimitPrice((current) => current + 100)}
                                disabled={submitting}
                            >
                                +
                            </button>
                        </div>
                    )}
                </div>

                <div className="order-form__field">
                    <span className="order-form__field-label">주문 수량</span>
                    <div className="order-form__stepper">
                        <button type="button" onClick={() => adjustQuantity(-1)} disabled={submitting}>-</button>
                        <input
                            type="text"
                            inputMode="numeric"
                            className="order-form__quantity-value"
                            value={quantity}
                            disabled={submitting}
                            onChange={(event) => {
                                const digitsOnly = event.target.value.replace(/[^0-9]/g, "");
                                const parsed = digitsOnly === "" ? 0 : Number(digitsOnly);
                                setQuantity(Math.max(0, Math.min(maxQuantity, parsed)));
                            }}
                            aria-label="주문 수량"
                        />
                        <button type="button" onClick={() => adjustQuantity(1)} disabled={submitting}>+</button>
                    </div>
                    <div className="order-form__quick-buttons">
                        <button type="button" onClick={() => adjustQuantity(1)} disabled={submitting}>+1</button>
                        <button type="button" onClick={() => adjustQuantity(10)} disabled={submitting}>+10</button>
                        <button type="button" onClick={() => setQuantity(maxQuantity)} disabled={submitting}>최대</button>
                    </div>
                </div>

                <div className="order-form__divider" aria-hidden="true" />

                <div className="order-form__field">
                    <span className="order-form__field-label">주문 가능 자산</span>
                    <strong className="order-form__field-value">{availableCash.toLocaleString()}원</strong>
                </div>

                <div className="order-form__field">
                    <span className="order-form__field-label">예상 금액</span>
                    <strong className="order-form__field-value">{expectedAmount.toLocaleString()}원</strong>
                </div>
            </div>

            <button
                type="button"
                className={`order-form__submit order-form__submit--${side.toLowerCase()}`}
                onClick={handleSubmit}
                disabled={submitting || !canSubmit}
            >
                {side === "BUY" ? "매수하기" : "매도하기"}
            </button>

            {showClosedPopup && (
                <div className="order-form__popup-overlay" role="dialog" aria-modal="true" aria-label="장 마감 안내">
                    <div className="order-form__popup">
                        <p className="order-form__popup-message">장이 마감되어 매수/매도할 수 없어요</p>
                        <button
                            type="button"
                            className="order-form__popup-close"
                            onClick={() => setShowClosedPopup(false)}
                        >
                            확인
                        </button>
                    </div>
                </div>
            )}
        </section>
    );
}
