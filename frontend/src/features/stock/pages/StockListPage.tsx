import { useParams } from "react-router";
import { MarketStatusBar } from "../components/MarketStatusBar";
import { StockDetailPanel } from "../components/StockDetailPanel";
import { StockListTable } from "../components/StockListTable";
import "./StockListPage.css";

export function StockListPage() {
    const { stockId } = useParams<{ stockId?: string }>();
    const parsedStockId = stockId ? Number(stockId) : undefined;

    return (
        <div className="stock-page stock-list-page">
            <MarketStatusBar />

            <div className="stock-list-layout">
                <StockListTable selectedStockId={parsedStockId} />
                {parsedStockId ? (
                    <StockDetailPanel stockId={parsedStockId} />
                ) : (
                    <section className="stock-list-empty panel">
                        <img className="stock-list-empty__image" src="/assets/stock/stock_search.png" alt="" aria-hidden="true" />
                        <h1>종목을 선택해주세요</h1>
                        <p>왼쪽 목록에서 종목을 클릭하면 상세 정보와 차트를 볼 수 있어요!</p>
                    </section>
                )}
            </div>
        </div>
    );
}
