import { ApiError } from "../../stock/api/httpClient";
import { useAssetSummary } from "../../stock/hooks/useAssetSummary";
import "./AssetsSummaryCard.css";

// 금액 자릿수가 늘어나면 칸(1/4 폭)에 다 안 들어가서 "원"만 다음 줄로 밀리던 문제 — 글자 수 기준으로
// 폰트 크기를 단계적으로 줄여서 항상 한 줄에 들어가게 한다(줄바꿈 자체는 CSS의 white-space:nowrap로 막음).
function valueSizeClass(text: string): string {
    if (text.length > 13) return " is-size-xs";
    if (text.length > 10) return " is-size-sm";
    return "";
}

export function AssetsSummaryCard() {
    const { summary, error } = useAssetSummary();

    if (error) {
        return (
            <section className="assets-summary-card" aria-label="내 자산 현황">
                <div className="assets-summary-card__header">
                    <div className="assets-summary-card__header-text">
                        <h2>내 자산 현황</h2>
                        <p>{error instanceof ApiError ? error.message : "자산 정보를 불러오지 못했어요. 잠시 후 다시 시도해주세요."}</p>
                    </div>
                </div>
            </section>
        );
    }

    if (!summary) return null;

    // '총 손익/총 수익률'은 랭킹과 동일한 누적 기준(총자산 − 누적 유입원금)을 쓴다. 보유 주식 평가손익(stockPnl)이 아님.
    const isProfit = summary.totalPnl > 0;
    const isLoss = summary.totalPnl < 0;
    const sign = isProfit ? "+" : "";
    const changeClass = isProfit ? " is-up" : isLoss ? " is-down" : "";
    const investedAmount = summary.totalAsset - summary.availableCash;
    const investedText = `${investedAmount.toLocaleString()}원`;
    const cashText = `${summary.availableCash.toLocaleString()}원`;
    const pnlText = `${sign}${summary.stockPnl.toLocaleString()}원`;
    const rateText = `${sign}${summary.stockReturnRate.toFixed(2)}%`;

    return (
        <section className="assets-summary-card" aria-label="내 자산 현황">
            <div className="assets-summary-card__header">
                <div className="assets-summary-card__header-text">
                    <h2>내 자산 현황</h2>
                    <p>지금까지의 투자가 만들어낸 나의 결과예요</p>
                </div>
                <div className="assets-summary-card__stat assets-summary-card__stat--main">
                    <p className="assets-summary-card__label">총 자산</p>
                    <p className="assets-summary-card__value">{summary.totalAsset.toLocaleString()}원</p>
                </div>
            </div>

            <div className="assets-summary-card__body">
                <div className="assets-summary-card__sub-stats">
                    <div className="assets-summary-card__stat">
                        <p className="assets-summary-card__label">투자 중인 금액</p>
                        <p className={`assets-summary-card__value${valueSizeClass(investedText)}`}>
                            {investedText}
                        </p>
                    </div>
                    <div className="assets-summary-card__stat">
                        <p className="assets-summary-card__label">투자 가능 금액</p>
                        <p className={`assets-summary-card__value${valueSizeClass(cashText)}`}>
                            {cashText}
                        </p>
                    </div>
                    <div className="assets-summary-card__stat">
                        <p className="assets-summary-card__label">총 손익</p>
                        <p className={`assets-summary-card__value${changeClass}`}>
                            {sign}{summary.totalPnl.toLocaleString()}원
                        </p>
                    </div>
                    <div className="assets-summary-card__stat">
                        <p className="assets-summary-card__label">총 수익률</p>
                        <p className={`assets-summary-card__value${changeClass}`}>
                            {sign}{summary.totalReturnRate.toFixed(2)}%
                        </p>
                    </div>
                </div>
            </div>
        </section>
    );
}
