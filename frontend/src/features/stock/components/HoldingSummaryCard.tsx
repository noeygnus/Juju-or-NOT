import type { StockHolding } from "../api/stockDetail";
import "./HoldingSummaryCard.css";

interface HoldingSummaryCardProps {
    holding: StockHolding | null;
}

export function HoldingSummaryCard({ holding }: HoldingSummaryCardProps) {
    if (!holding) {
        return (
            <section className="holding-summary-card" aria-label="내 보유 현황">
                <h3 className="holding-summary-card__title">내 보유 현황</h3>
                <p className="holding-summary-card__empty">이 종목은 보유하고 있지 않아요.</p>
            </section>
        );
    }

    const isProfit = holding.evaluationPnl >= 0;

    return (
        <section className="holding-summary-card" aria-label="내 보유 현황">
            <h3 className="holding-summary-card__title">내 보유 현황</h3>
            <div className="holding-summary-card__grid">
                <div>
                    <p className="holding-summary-card__label">보유 수량</p>
                    <p className="holding-summary-card__value">{holding.quantity}주</p>
                </div>
                <div>
                    <p className="holding-summary-card__label">평균 매수가</p>
                    <p className="holding-summary-card__value">{holding.averagePrice.toLocaleString()}원</p>
                </div>
                <div>
                    <p className="holding-summary-card__label">평가 금액</p>
                    <p className="holding-summary-card__value">{holding.evaluationAmount.toLocaleString()}원</p>
                </div>
                <div>
                    <p className="holding-summary-card__label">평가 손익</p>
                    <p className={`holding-summary-card__value${isProfit ? " is-up" : " is-down"}`}>
                        {isProfit ? "+" : ""}
                        {holding.evaluationPnl.toLocaleString()}원
                    </p>
                </div>
                <div>
                    <p className="holding-summary-card__label">수익률</p>
                    <p className={`holding-summary-card__value${isProfit ? " is-up" : " is-down"}`}>
                        {isProfit ? "+" : ""}
                        {holding.returnRate.toFixed(2)}%
                    </p>
                </div>
            </div>
        </section>
    );
}
