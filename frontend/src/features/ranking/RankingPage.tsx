import { MarketStatusBar } from "../stock/components/MarketStatusBar";
import { RankingSearch } from "./components/RankingSearch";
import { RankingTable } from "./components/RankingTable";
import { RankingTrendChart } from "./components/RankingTrendChart";
import "./RankingPage.css";

export function RankingPage() {
    return (
        <div className="stock-page">
            <MarketStatusBar />

            <div className="ranking-layout">
                <RankingTable />
                <div className="ranking-layout__col">
                    <RankingSearch />
                    <RankingTrendChart />
                </div>
            </div>
        </div>
    );
}
