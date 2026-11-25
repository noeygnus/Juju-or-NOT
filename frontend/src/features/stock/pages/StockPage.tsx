import { AssetSummaryCard } from "../components/AssetSummaryCard";
import { InvestmentRankingPreview } from "../components/InvestmentRankingPreview";
import { MarketBriefingCard } from "../components/MarketBriefingCard";
import { MarketStatusBar } from "../components/MarketStatusBar";
import { StockRankingPreview } from "../components/StockRankingPreview";
import "./StockPage.css";

export function StockPage() {
    return (
        <div className="stock-page">
            <MarketStatusBar />

            <div className="stock-main-columns">
                <div className="stock-main-column">
                    <AssetSummaryCard />
                    <InvestmentRankingPreview />
                </div>
                <div className="stock-main-column">
                    <StockRankingPreview />
                    <MarketBriefingCard />
                </div>
            </div>
        </div>
    );
}
