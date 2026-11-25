import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router";
import { ApiError } from "../api/httpClient";
import { subscribeTopic } from "../api/socketClient";
import { getStocks, type StockSummary } from "../api/stocks";
import "./StockRankingPreview.css";

interface StockPriceEvent {
    stockId: number;
    currentPrice: number;
    changeRate: number;
    volume: number;
}

function sortStocksByVolume(items: StockSummary[]): StockSummary[] {
    return [...items].sort((a, b) => b.volume - a.volume);
}

export function StockRankingPreview() {
    const navigate = useNavigate();
    const [allItems, setAllItems] = useState<StockSummary[]>([]);
    const [error, setError] = useState<unknown>(null);

    useEffect(() => {
        let cancelled = false;
        getStocks()
            .then((next) => {
                if (!cancelled) setAllItems(next);
            })
            .catch((err: unknown) => {
                if (!cancelled) {
                    console.error("종목 목록 조회 실패", err);
                    setError(err);
                }
            });
        return () => {
            cancelled = true;
        };
    }, []);

    useEffect(() => {
        return subscribeTopic<StockPriceEvent>("/topic/stocks/prices", (event) => {
            setAllItems((current) =>
                current.map((item) =>
                    item.stockId === event.stockId
                        ? { ...item, price: event.currentPrice, changePercent: event.changeRate, volume: event.volume }
                        : item,
                ),
            );
        });
    }, []);

    const items = sortStocksByVolume(allItems).slice(0, 5);

    return (
        <section className="stock-ranking-preview" aria-label="실시간 주목 종목">
            <div className="stock-ranking-preview__header">
                <h2>실시간 종목 순위</h2>
                <Link className="stock-ranking-preview__more" to="/stock/list">더보기 &gt;</Link>
            </div>

            {error !== null && (
                <p className="stock-ranking-preview__error">
                    {error instanceof ApiError ? error.message : "종목 정보를 불러오지 못했어요. 잠시 후 다시 시도해주세요."}
                </p>
            )}

            <table className="stock-ranking-preview__table">
                <colgroup>
                    <col className="stock-ranking-preview__col-rank" />
                    <col className="stock-ranking-preview__col-name" />
                    <col className="stock-ranking-preview__col-price" />
                    <col className="stock-ranking-preview__col-change" />
                    <col className="stock-ranking-preview__col-volume" />
                </colgroup>
                <thead>
                    <tr>
                        <th>순위</th>
                        <th>종목명</th>
                        <th>현재가</th>
                        <th>등락률</th>
                        <th>거래량</th>
                    </tr>
                </thead>
                <tbody>
                    {items.map((item, index) => {
                        const rank = index + 1;
                        return (
                            <tr
                                key={item.stockId}
                                className="stock-ranking-preview__row"
                                onClick={(event) => {
                                    if ((event.target as HTMLElement).closest("a")) return;
                                    navigate(`/stock/list/${item.stockId}`);
                                }}
                            >
                                <td className="stock-ranking-preview__rank">{rank}</td>
                                <td>
                                    <Link to={`/stock/list/${item.stockId}`} className="stock-ranking-preview__name">
                                        {item.name}
                                    </Link>
                                </td>
                                <td>{item.price.toLocaleString()}원</td>
                                <td className={item.changePercent >= 0 ? "is-up" : "is-down"}>
                                    {item.changePercent >= 0 ? "+" : ""}
                                    {item.changePercent.toFixed(2)}%
                                </td>
                                <td>{item.volume.toLocaleString()}</td>
                            </tr>
                        );
                    })}
                </tbody>
            </table>
        </section>
    );
}
