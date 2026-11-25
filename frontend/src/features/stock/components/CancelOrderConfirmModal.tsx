import type { PendingOrder } from "../api/orders";
import "./CancelOrderConfirmModal.css";

interface CancelOrderConfirmModalProps {
    order: PendingOrder;
    stockName: string;
    isSubmitting: boolean;
    onConfirm: () => void;
    onClose: () => void;
}

export function CancelOrderConfirmModal({
    order,
    stockName,
    isSubmitting,
    onConfirm,
    onClose,
}: CancelOrderConfirmModalProps) {
    const sideLabel = order.side === "SELL" ? "매도" : "매수";

    return (
        <div className="cancel-order-confirm-modal__overlay" onClick={onClose}>
            <div
                className="cancel-order-confirm-modal__panel"
                role="dialog"
                aria-modal="true"
                aria-label="예약 주문 취소 확인"
                onClick={(event) => event.stopPropagation()}
            >
                <h2 className="cancel-order-confirm-modal__title">
                    {stockName} {sideLabel} 예약을 취소할까요?
                </h2>

                <dl className="cancel-order-confirm-modal__summary">
                    <div>
                        <dt>수량</dt>
                        <dd>{order.quantity.toLocaleString()}주</dd>
                    </div>
                    <div>
                        <dt>지정가</dt>
                        <dd>{order.limitPrice.toLocaleString()}원</dd>
                    </div>
                </dl>

                <div className="cancel-order-confirm-modal__actions">
                    <button
                        type="button"
                        className="cancel-order-confirm-modal__close"
                        onClick={onClose}
                        disabled={isSubmitting}
                    >
                        닫기
                    </button>
                    <button
                        type="button"
                        className="cancel-order-confirm-modal__confirm"
                        onClick={onConfirm}
                        disabled={isSubmitting}
                    >
                        {isSubmitting ? "취소하는 중..." : "취소하기"}
                    </button>
                </div>
            </div>
        </div>
    );
}
