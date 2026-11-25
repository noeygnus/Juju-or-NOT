import { ApiError } from "../api/httpClient";
import { Link } from "react-router";
import { useAssetSummary } from "../hooks/useAssetSummary";
import "./AssetSummaryCard.css";

export function AssetSummaryCard() {
    const { summary, error } = useAssetSummary();

    if (error) {
        return (
            <section className="asset-summary-card" aria-label="내 자산 현황">
                <h2 className="asset-summary-card__title">내 자산 요약</h2>
                <p className="asset-summary-card__label">자산 정보를 불러오지 못했어요.</p>
                <p className="asset-summary-card__stat-label">
                    {error instanceof ApiError ? error.message : "잠시 후 다시 시도해주세요."}
                </p>
            </section>
        );
    }

    if (!summary) return null;

    const isProfit = summary.stockPnl > 0;
    const isLoss = summary.stockPnl < 0;
    const sign = isProfit ? "+" : "";
    const changeClass = isProfit ? " is-up" : isLoss ? " is-down" : "";
    const investedAmount = summary.totalAsset - summary.availableCash;

    return (
        <section className="asset-summary-card" aria-label="내 자산 현황">
            <h2 className="asset-summary-card__title">내 자산 요약</h2>
            <p className="asset-summary-card__label">투자 중인 금액</p>
            <p className="asset-summary-card__total">{investedAmount.toLocaleString()}원</p>

            <Link className="asset-summary-card__more" to="/portfolio">더보기 &gt;</Link>
            <div className="asset-summary-card__stats">
                <div className="asset-summary-card__stat">
                    <p className="asset-summary-card__stat-label">투자 가능 금액</p>
                    <p className="asset-summary-card__stat-value">
                        {summary.availableCash.toLocaleString()}원
                    </p>
                </div>
                <div className="asset-summary-card__stat">
                    <p className="asset-summary-card__stat-label">평가 손익</p>
                    <p className={`asset-summary-card__stat-value${changeClass}`}>
                        {sign}{summary.stockPnl.toLocaleString()}원
                    </p>
                </div>
                <div className="asset-summary-card__stat">
                    <p className="asset-summary-card__stat-label">수익률</p>
                    <p className={`asset-summary-card__stat-value${changeClass}`}>
                        {sign}{summary.stockReturnRate.toFixed(2)}%
                    </p>
                </div>
            </div>
        </section>
    );
}
