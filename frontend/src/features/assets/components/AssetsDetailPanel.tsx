import { useEffect, useState } from "react";
import { getHoldings } from "../api/holdings";
import { HoldingsTable } from "./HoldingsTable";
import { TransactionsTable } from "./TransactionsTable";
import "./AssetsDetailPanel.css";

type DetailTab = "holdings" | "transactions";

export function AssetsDetailPanel() {
    const [tab, setTab] = useState<DetailTab>("holdings");
    const [holdingCount, setHoldingCount] = useState(0);

    useEffect(() => {
        let cancelled = false;
        getHoldings().then((next) => {
            if (!cancelled) setHoldingCount(next.length);
        });
        return () => {
            cancelled = true;
        };
    }, []);

    return (
        <section className="assets-detail-panel" aria-label="보유 자산 상세">
            <div className="assets-detail-panel__header">
                <h2>보유 자산 상세</h2>
                <div className="assets-detail-panel__tabs">
                    <button
                        type="button"
                        className={`assets-detail-panel__tab${tab === "holdings" ? " is-active" : ""}`}
                        onClick={() => setTab("holdings")}
                    >
                        보유 종목 ({holdingCount})
                    </button>
                    <button
                        type="button"
                        className={`assets-detail-panel__tab${tab === "transactions" ? " is-active" : ""}`}
                        onClick={() => setTab("transactions")}
                    >
                        전체 거래내역
                    </button>
                </div>
            </div>

            <div className="assets-detail-panel__body">
                {tab === "holdings" ? <HoldingsTable /> : <TransactionsTable />}
            </div>
        </section>
    );
}
