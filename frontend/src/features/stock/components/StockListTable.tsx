import { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router";
import toast from "react-hot-toast";
import { getHoldings, type Holding } from "../../assets/api/holdings";
import { trackEvent } from "../../../shared/lib/analytics";
import { ApiError } from "../api/httpClient";
import {
    cancelOrder,
    getPendingOrders,
    subscribeOrderResults,
    subscribePortfolioUpdates,
    type PendingOrder,
} from "../api/orders";
import { subscribeTopic } from "../api/socketClient";
import { getStocks, type StockSummary } from "../api/stocks";
import { SearchInput } from "../../../shared/ui/SearchInput";
import { CancelOrderConfirmModal } from "./CancelOrderConfirmModal";
import "./StockListTable.css";

interface StockListTableProps {
    selectedStockId?: number;
}

interface StockPriceEvent {
    stockId: number;
    currentPrice: number;
    changeRate: number;
    volume: number;
}

type ListTab = "all" | "holdings" | "pending";
type SortDirection = "asc" | "desc";
type AllSortColumn = "name" | "price" | "change" | "volume";
type HoldingsSortColumn = "name" | "quantity" | "averagePrice" | "pnl" | "returnRate" | "evaluation" | "currentPrice";
type PendingSortColumn = "name" | "quantity" | "limitPrice" | "createdAt";

interface SortState<Column extends string> {
    column: Column;
    direction: SortDirection;
}

interface HoldingRow {
    item: StockSummary;
    quantity: number;
    averagePrice: number;
    evaluationAmount: number;
    evaluationPnl: number;
    returnRate: number;
}

interface PendingRow {
    order: PendingOrder;
    stockName: string;
}

const PAGE_SIZE = 10;

/* 탭마다 행 콘텐츠 높이가 달라서(보유 종목은 2줄 스택), 패널 높이를 꽉 채운 것으로 볼 행 개수 기준이 다르다. */
const FULL_PAGE_THRESHOLD: Record<ListTab, number> = { all: 10, holdings: 7, pending: 10 };

const TIME_FORMATTER = new Intl.DateTimeFormat("ko-KR", {
    timeZone: "Asia/Seoul",
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
});

function formatTime(iso: string): string {
    return TIME_FORMATTER.format(new Date(iso));
}

function compareAll(a: StockSummary, b: StockSummary, column: AllSortColumn): number {
    switch (column) {
        case "name": return a.name.localeCompare(b.name, "ko");
        case "price": return a.price - b.price;
        case "change": return a.changePercent - b.changePercent;
        case "volume": return a.volume - b.volume;
    }
}

function compareHoldings(a: HoldingRow, b: HoldingRow, column: HoldingsSortColumn): number {
    switch (column) {
        case "name": return a.item.name.localeCompare(b.item.name, "ko");
        case "quantity": return a.quantity - b.quantity;
        case "averagePrice": return a.averagePrice - b.averagePrice;
        case "pnl": return a.evaluationPnl - b.evaluationPnl;
        case "returnRate": return a.returnRate - b.returnRate;
        case "evaluation": return a.evaluationAmount - b.evaluationAmount;
        case "currentPrice": return a.item.price - b.item.price;
    }
}

function comparePending(a: PendingRow, b: PendingRow, column: PendingSortColumn): number {
    switch (column) {
        case "name": return a.stockName.localeCompare(b.stockName, "ko");
        case "quantity": return a.order.quantity - b.order.quantity;
        case "limitPrice": return a.order.limitPrice - b.order.limitPrice;
        case "createdAt": return a.order.createdAt.localeCompare(b.order.createdAt);
    }
}

/** 열 헤더 클릭 정렬 화살표 — 비활성 열은 위아래 둘 다 옅게, 활성 열은 현재 방향만 진하게 표시한다. */
function SortIndicator({ active, direction }: { active: boolean; direction: SortDirection }) {
    return (
        <span className="stock-list-table__sort-indicator" aria-hidden="true">
            <span className={active && direction === "asc" ? "is-active" : undefined}>▲</span>
            <span className={active && direction === "desc" ? "is-active" : undefined}>▼</span>
        </span>
    );
}

export function StockListTable({ selectedStockId }: StockListTableProps) {
    const navigate = useNavigate();
    const [tab, setTab] = useState<ListTab>("all");
    const [allSort, setAllSort] = useState<SortState<AllSortColumn>>({ column: "volume", direction: "desc" });
    const [holdingsSort, setHoldingsSort] = useState<SortState<HoldingsSortColumn>>({ column: "evaluation", direction: "desc" });
    const [pendingSort, setPendingSort] = useState<SortState<PendingSortColumn>>({ column: "createdAt", direction: "desc" });
    const [search, setSearch] = useState("");
    const [page, setPage] = useState(1);
    const [allItems, setAllItems] = useState<StockSummary[]>([]);
    const [holdingsById, setHoldingsById] = useState<Map<number, Holding>>(new Map());
    const [pendingOrders, setPendingOrders] = useState<PendingOrder[]>([]);
    const [cancelTarget, setCancelTarget] = useState<PendingRow | null>(null);
    const [cancelingOrderId, setCancelingOrderId] = useState<string | null>(null);

    useEffect(() => {
        let cancelled = false;
        getStocks().then((next) => {
            if (!cancelled) setAllItems(next);
        });
        return () => {
            cancelled = true;
        };
    }, []);

    useEffect(() => {
        let cancelled = false;
        const loadHoldings = () => {
            getHoldings().then((next) => {
                if (!cancelled) {
                    setHoldingsById(new Map(next.map((holding) => [holding.stockId, holding])));
                }
            });
        };

        loadHoldings();
        const unsubscribe = subscribeOrderResults((event) => {
            if (event.status === "FILLED") loadHoldings();
        });

        return () => {
            cancelled = true;
            unsubscribe();
        };
    }, []);

    useEffect(() => {
        let cancelled = false;
        const loadPending = () => {
            getPendingOrders().then((next) => {
                if (!cancelled) setPendingOrders(next);
            });
        };

        loadPending();
        const unsubscribeFilled = subscribeOrderResults((event) => {
            if (event.status === "FILLED") loadPending();
        });
        const unsubscribePortfolio = subscribePortfolioUpdates(loadPending);

        return () => {
            cancelled = true;
            unsubscribeFilled();
            unsubscribePortfolio();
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

    const toggleAllSort = (column: AllSortColumn) => {
        setAllSort((current) => current.column === column
            ? { column, direction: current.direction === "asc" ? "desc" : "asc" }
            : { column, direction: "desc" });
        setPage(1);
    };

    const toggleHoldingsSort = (column: HoldingsSortColumn) => {
        setHoldingsSort((current) => current.column === column
            ? { column, direction: current.direction === "asc" ? "desc" : "asc" }
            : { column, direction: "desc" });
        setPage(1);
    };

    const togglePendingSort = (column: PendingSortColumn) => {
        setPendingSort((current) => current.column === column
            ? { column, direction: current.direction === "asc" ? "desc" : "asc" }
            : { column, direction: "desc" });
        setPage(1);
    };

    const handleCancelOrder = async () => {
        if (!cancelTarget) return;
        const { orderId } = cancelTarget.order;
        setCancelingOrderId(orderId);
        try {
            await cancelOrder(orderId);
            setPendingOrders((current) => current.filter((order) => order.orderId !== orderId));
            toast.success("예약 주문을 취소했어요.");
            setCancelTarget(null);
        } catch (err) {
            const message = err instanceof ApiError ? err.message : "예약 취소에 실패했어요. 잠시 후 다시 시도해주세요.";
            toast.error(message);
        } finally {
            setCancelingOrderId(null);
        }
    };

    const searchText = search.trim().toLowerCase();

    const sortedAllItems = allItems
        .filter((item) => (searchText ? item.name.toLowerCase().includes(searchText) : true))
        .sort((a, b) => {
            const result = compareAll(a, b, allSort.column);
            return allSort.direction === "asc" ? result : -result;
        });

    const holdingRows: HoldingRow[] = allItems
        .filter((item) => holdingsById.has(item.stockId))
        .filter((item) => (searchText ? item.name.toLowerCase().includes(searchText) : true))
        .map((item) => {
            const holding = holdingsById.get(item.stockId);
            const quantity = holding?.quantity ?? 0;
            const averagePrice = holding?.averagePrice ?? 0;
            const evaluationAmount = item.price * quantity;
            const evaluationPnl = (item.price - averagePrice) * quantity;
            const returnRate = averagePrice > 0 ? ((item.price - averagePrice) / averagePrice) * 100 : 0;
            return { item, quantity, averagePrice, evaluationAmount, evaluationPnl, returnRate };
        })
        .sort((a, b) => {
            const result = compareHoldings(a, b, holdingsSort.column);
            return holdingsSort.direction === "asc" ? result : -result;
        });

    const stockNameById = new Map(allItems.map((item) => [item.stockId, item.name]));
    const pendingRows: PendingRow[] = pendingOrders
        .map((order) => ({ order, stockName: stockNameById.get(order.stockId) ?? "-" }))
        .filter((row) => (searchText ? row.stockName.toLowerCase().includes(searchText) : true))
        .sort((a, b) => {
            const result = comparePending(a, b, pendingSort.column);
            return pendingSort.direction === "asc" ? result : -result;
        });

    const filteredCount =
        tab === "holdings" ? holdingRows.length : tab === "pending" ? pendingRows.length : sortedAllItems.length;
    const pageCount = Math.max(1, Math.ceil(filteredCount / PAGE_SIZE));
    const currentPage = Math.min(page, pageCount);
    const pageStart = (currentPage - 1) * PAGE_SIZE;
    const pageEnd = currentPage * PAGE_SIZE;
    const pageHoldingRows = holdingRows.slice(pageStart, pageEnd);
    const pagePendingRows = pendingRows.slice(pageStart, pageEnd);
    const pageAllItems = sortedAllItems.slice(pageStart, pageEnd);
    const currentPageRowCount =
        tab === "holdings" ? pageHoldingRows.length : tab === "pending" ? pagePendingRows.length : pageAllItems.length;
    const isFullPage = currentPageRowCount >= FULL_PAGE_THRESHOLD[tab];

    useEffect(() => {
        if (!searchText) return;
        const timeoutId = window.setTimeout(() => {
            trackEvent("stock_search", { result_count: filteredCount });
        }, 500);
        return () => window.clearTimeout(timeoutId);
    }, [searchText, filteredCount]);

    const goToStock = (stockId: number) => (event: React.MouseEvent<HTMLTableRowElement>) => {
        if ((event.target as HTMLElement).closest("a")) return;
        navigate(`/stock/list/${stockId}`);
    };

    const isEmpty =
        tab === "holdings" ? pageHoldingRows.length === 0
            : tab === "pending" ? pagePendingRows.length === 0
                : pageAllItems.length === 0;

    return (
        <>
        <section className="stock-list-table" aria-label="종목 목록">
            <div className="stock-list-table__tabs">
                <button
                    type="button"
                    className={`stock-list-table__tab${tab === "all" ? " is-active" : ""}`}
                    onClick={() => setTab("all")}
                >
                    전체 종목
                </button>
                <button
                    type="button"
                    className={`stock-list-table__tab${tab === "holdings" ? " is-active" : ""}`}
                    onClick={() => setTab("holdings")}
                >
                    보유 종목
                </button>
                <button
                    type="button"
                    className={`stock-list-table__tab${tab === "pending" ? " is-active" : ""}`}
                    onClick={() => setTab("pending")}
                >
                    미체결
                </button>
            </div>

            {tab === "pending" && (
                <p className="stock-list-table__notice">미체결 종목의 마감시각은 18:00 입니다.</p>
            )}

            <div className="stock-list-table__controls">
                <SearchInput
                    className="stock-list-table__search-wrap"
                    value={search}
                    onChange={setSearch}
                    placeholder="종목명을 검색하세요"
                    ariaLabel="종목명 검색"
                />
            </div>

            {isEmpty ? (
                <p className="stock-list-table__empty">
                    {tab === "holdings"
                        ? "보유 중인 종목이 없어요."
                        : tab === "pending"
                            ? "미체결 예약 주문이 없어요."
                            : "검색 결과가 없어요."}
                </p>
            ) : (
                <table className={isFullPage ? "stock-list-table__table--full" : undefined}>
                    <thead>
                        {tab === "pending" ? (
                            <tr>
                                <th className="is-sortable" onClick={() => togglePendingSort("name")}>
                                    종목명
                                    <SortIndicator active={pendingSort.column === "name"} direction={pendingSort.direction} />
                                </th>
                                <th>구분</th>
                                <th className="is-sortable" onClick={() => togglePendingSort("quantity")}>
                                    수량
                                    <SortIndicator active={pendingSort.column === "quantity"} direction={pendingSort.direction} />
                                </th>
                                <th className="is-sortable" onClick={() => togglePendingSort("limitPrice")}>
                                    지정가
                                    <SortIndicator active={pendingSort.column === "limitPrice"} direction={pendingSort.direction} />
                                </th>
                                <th className="is-sortable" onClick={() => togglePendingSort("createdAt")}>
                                    접수시각
                                    <SortIndicator active={pendingSort.column === "createdAt"} direction={pendingSort.direction} />
                                </th>
                                <th>취소</th>
                            </tr>
                        ) : tab === "holdings" ? (
                            <tr>
                                <th className="is-sortable" onClick={() => toggleHoldingsSort("name")}>
                                    종목명
                                    <SortIndicator active={holdingsSort.column === "name"} direction={holdingsSort.direction} />
                                </th>
                                <th className="is-sortable" onClick={() => toggleHoldingsSort("quantity")}>
                                    보유수량
                                    <SortIndicator active={holdingsSort.column === "quantity"} direction={holdingsSort.direction} />
                                </th>
                                <th className="is-sortable" onClick={() => toggleHoldingsSort("averagePrice")}>
                                    평단가
                                    <SortIndicator active={holdingsSort.column === "averagePrice"} direction={holdingsSort.direction} />
                                </th>
                                <th>
                                    <span className="stock-list-table__stack-line is-sortable" onClick={() => toggleHoldingsSort("pnl")}>
                                        평가손익
                                        <SortIndicator active={holdingsSort.column === "pnl"} direction={holdingsSort.direction} />
                                    </span>
                                    <span
                                        className="stock-list-table__stack-line stock-list-table__stack-line--secondary is-sortable"
                                        onClick={() => toggleHoldingsSort("returnRate")}
                                    >
                                        수익률
                                        <SortIndicator active={holdingsSort.column === "returnRate"} direction={holdingsSort.direction} />
                                    </span>
                                </th>
                                <th>
                                    <span className="stock-list-table__stack-line is-sortable" onClick={() => toggleHoldingsSort("evaluation")}>
                                        평가금액
                                        <SortIndicator active={holdingsSort.column === "evaluation"} direction={holdingsSort.direction} />
                                    </span>
                                    <span
                                        className="stock-list-table__stack-line stock-list-table__stack-line--secondary is-sortable"
                                        onClick={() => toggleHoldingsSort("currentPrice")}
                                    >
                                        현재가
                                        <SortIndicator active={holdingsSort.column === "currentPrice"} direction={holdingsSort.direction} />
                                    </span>
                                </th>
                            </tr>
                        ) : (
                            <tr>
                                <th className="is-sortable" onClick={() => toggleAllSort("name")}>
                                    종목명
                                    <SortIndicator active={allSort.column === "name"} direction={allSort.direction} />
                                </th>
                                <th className="is-sortable" onClick={() => toggleAllSort("price")}>
                                    현재가
                                    <SortIndicator active={allSort.column === "price"} direction={allSort.direction} />
                                </th>
                                <th className="is-sortable" onClick={() => toggleAllSort("change")}>
                                    등락률
                                    <SortIndicator active={allSort.column === "change"} direction={allSort.direction} />
                                </th>
                                <th className="is-sortable" onClick={() => toggleAllSort("volume")}>
                                    거래량
                                    <SortIndicator active={allSort.column === "volume"} direction={allSort.direction} />
                                </th>
                            </tr>
                        )}
                    </thead>
                    <tbody>
                        {tab === "pending"
                            ? pagePendingRows.map((row) => {
                                const { order, stockName } = row;
                                return (
                                    <tr key={order.orderId}>
                                        <td>
                                            <Link to={`/stock/list/${order.stockId}`} className="stock-list-table__name">
                                                {stockName}
                                            </Link>
                                        </td>
                                        <td className={order.side === "SELL" ? "is-down" : "is-up"}>
                                            {order.side === "SELL" ? "매도" : "매수"}
                                        </td>
                                        <td>{order.quantity.toLocaleString()}주</td>
                                        <td>{order.limitPrice.toLocaleString()}원</td>
                                        <td>{formatTime(order.createdAt)}</td>
                                        <td>
                                            <button
                                                type="button"
                                                className="stock-list-table__cancel-button"
                                                onClick={() => setCancelTarget(row)}
                                                disabled={cancelingOrderId === order.orderId}
                                                aria-label="예약 취소"
                                            >
                                                취소
                                            </button>
                                        </td>
                                    </tr>
                                );
                            })
                            : tab === "holdings"
                            ? pageHoldingRows.map(({ item, quantity, averagePrice, evaluationAmount, evaluationPnl, returnRate }) => {
                                const rowClassName = `stock-list-table__row${item.stockId === selectedStockId ? " is-selected" : ""}`;
                                const isProfit = evaluationPnl >= 0;
                                return (
                                    <tr key={item.stockId} className={rowClassName} onClick={goToStock(item.stockId)}>
                                        <td>
                                            <Link to={`/stock/list/${item.stockId}`} className="stock-list-table__name">
                                                {item.name}
                                            </Link>
                                        </td>
                                        <td>{quantity.toLocaleString()}주</td>
                                        <td>{averagePrice.toLocaleString()}원</td>
                                        <td className={isProfit ? "is-up" : "is-down"}>
                                            <span className="stock-list-table__stack-line">
                                                {isProfit ? "+" : ""}
                                                {evaluationPnl.toLocaleString()}원
                                            </span>
                                            <span className="stock-list-table__stack-line stock-list-table__stack-line--secondary">
                                                {isProfit ? "+" : ""}
                                                {returnRate.toFixed(2)}%
                                            </span>
                                        </td>
                                        <td>
                                            <span className="stock-list-table__stack-line">
                                                {evaluationAmount.toLocaleString()}원
                                            </span>
                                            <span className="stock-list-table__stack-line stock-list-table__stack-line--secondary">
                                                {item.price.toLocaleString()}원
                                            </span>
                                        </td>
                                    </tr>
                                );
                            })
                            : pageAllItems.map((item) => {
                                const rowClassName = `stock-list-table__row${item.stockId === selectedStockId ? " is-selected" : ""}`;
                                return (
                                    <tr key={item.stockId} className={rowClassName} onClick={goToStock(item.stockId)}>
                                        <td>
                                            <Link to={`/stock/list/${item.stockId}`} className="stock-list-table__name">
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
            )}

            {pageCount > 1 && (
                <div className="stock-list-table__pagination" aria-label="페이지 이동">
                    <button
                        type="button"
                        className="stock-list-table__page-arrow"
                        disabled={currentPage === 1}
                        onClick={() => setPage(currentPage - 1)}
                        aria-label="이전 페이지"
                    >
                        &lt;
                    </button>
                    {Array.from({ length: pageCount }, (_, index) => index + 1).map((pageNumber) => (
                        <button
                            key={pageNumber}
                            type="button"
                            className={`stock-list-table__page-number${pageNumber === currentPage ? " is-active" : ""}`}
                            onClick={() => setPage(pageNumber)}
                        >
                            {pageNumber}
                        </button>
                    ))}
                    <button
                        type="button"
                        className="stock-list-table__page-arrow"
                        disabled={currentPage === pageCount}
                        onClick={() => setPage(currentPage + 1)}
                        aria-label="다음 페이지"
                    >
                        &gt;
                    </button>
                </div>
            )}
        </section>

        {cancelTarget && (
            <CancelOrderConfirmModal
                order={cancelTarget.order}
                stockName={cancelTarget.stockName}
                isSubmitting={cancelingOrderId === cancelTarget.order.orderId}
                onConfirm={() => void handleCancelOrder()}
                onClose={() => setCancelTarget(null)}
            />
        )}
        </>
    );
}
