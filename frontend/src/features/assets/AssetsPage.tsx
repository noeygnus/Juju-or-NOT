import { useEffect, useState } from "react";
import { trackEvent } from "../../shared/lib/analytics";
import { MarketStatusBar } from "../stock/components/MarketStatusBar";
import { AssetsDetailPanel } from "./components/AssetsDetailPanel";
import { AssetsSummaryCard } from "./components/AssetsSummaryCard";
import { DailyRecordPanel } from "./components/DailyRecordPanel";
import { PnlCalendar } from "./components/PnlCalendar";
import "./AssetsPage.css";

export function AssetsPage() {
    const [selectedDate, setSelectedDate] = useState<string | null>(null);

    useEffect(() => {
        trackEvent("portfolio_view");
    }, []);

    return (
        <div className="stock-page">
            <MarketStatusBar />

            <div className="assets-layout">
                <div className="assets-layout__col">
                    <AssetsSummaryCard />
                    <AssetsDetailPanel />
                </div>
                <div className="assets-layout__col">
                    <PnlCalendar selectedDate={selectedDate} onSelectDate={setSelectedDate} />
                    {selectedDate && (
                        <DailyRecordPanel date={selectedDate} onClose={() => setSelectedDate(null)} />
                    )}
                </div>
            </div>
        </div>
    );
}
