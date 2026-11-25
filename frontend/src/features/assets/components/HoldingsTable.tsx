import { useEffect, useState } from "react";
import { Link } from "react-router";
import { ApiError } from "../../stock/api/httpClient";
import { getHoldings, type Holding } from "../api/holdings";

type SortDirection = "asc" | "desc";
type SortColumn =
    | "name"
    | "quantity"
    | "evaluationPnl"
    | "evaluationAmount"
    | "currentPrice"
    | "evaluationReturnRate"
    | "purchaseAmount"
    | "averagePrice";

interface SortState {
    column: SortColumn;
    direction: SortDirection;
}

function compareHoldings(a: Holding, b: Holding, column: SortColumn): number {
    if (column === "name") return a.name.localeCompare(b.name, "ko");
    return a[column] - b[column];
}

function SortIndicator({ active, direction }: { active: boolean; direction: SortDirection }) {
    return (
        <span className="assets-table__sort-indicator" aria-hidden="true">
            <span className={active && direction === "asc" ? "is-active" : undefined}>▲</span>
            <span className={active && direction === "desc" ? "is-active" : undefined}>▼</span>
        </span>
    );
}

function SortableHeader({
    column,
    label,
    sort,
    onSort,
}: {
    column: SortColumn;
    label: string;
    sort: SortState;
    onSort: (column: SortColumn) => void;
}) {
    const active = sort.column === column;

    return (
        <th aria-sort={active ? (sort.direction === "asc" ? "ascending" : "descending") : "none"}>
            <button type="button" className="assets-table__sort-button" onClick={() => onSort(column)}>
                {label}
                <SortIndicator active={active} direction={sort.direction} />
            </button>
        </th>
    );
}

export function HoldingsTable() {
    const [holdings, setHoldings] = useState<Holding[]>([]);
    const [error, setError] = useState<unknown>(null);
    const [sort, setSort] = useState<SortState>({ column: "evaluationAmount", direction: "desc" });

    useEffect(() => {
        let cancelled = false;
        getHoldings()
            .then((next) => {
                if (!cancelled) setHoldings(next);
            })
            .catch((err: unknown) => {
                if (!cancelled) {
                    console.error("보유 종목 조회 실패", err);
                    setError(err);
                }
            });
        return () => {
            cancelled = true;
        };
    }, []);

    if (error !== null) {
        return (
            <p className="assets-table__empty">
                {error instanceof ApiError ? error.message : "보유 종목을 불러오지 못했어요. 잠시 후 다시 시도해주세요."}
            </p>
        );
    }

    if (holdings.length === 0) {
        return <p className="assets-table__empty">보유 중인 종목이 없어요.</p>;
    }

    const toggleSort = (column: SortColumn) => {
        setSort((current) => current.column === column
            ? { column, direction: current.direction === "asc" ? "desc" : "asc" }
            : { column, direction: column === "name" ? "asc" : "desc" });
    };

    const sortedHoldings = [...holdings].sort((a, b) => {
        const result = compareHoldings(a, b, sort.column);
        if (result !== 0) return sort.direction === "asc" ? result : -result;
        return a.stockId - b.stockId;
    });

    return (
        <div className="assets-table__scroll">
            <table className="assets-table">
                <thead>
                    <tr>
                        <SortableHeader column="name" label="종목명" sort={sort} onSort={toggleSort} />
                        <SortableHeader column="quantity" label="보유수량" sort={sort} onSort={toggleSort} />
                        <SortableHeader column="evaluationPnl" label="평가손익" sort={sort} onSort={toggleSort} />
                        <SortableHeader column="evaluationAmount" label="평가금액" sort={sort} onSort={toggleSort} />
                        <SortableHeader column="currentPrice" label="현재가" sort={sort} onSort={toggleSort} />
                        <SortableHeader column="evaluationReturnRate" label="수익률" sort={sort} onSort={toggleSort} />
                        <SortableHeader column="purchaseAmount" label="매입금액" sort={sort} onSort={toggleSort} />
                        <SortableHeader column="averagePrice" label="평균단가" sort={sort} onSort={toggleSort} />
                    </tr>
                </thead>
                <tbody>
                    {sortedHoldings.map((holding) => {
                        const isProfit = holding.evaluationPnl >= 0;

                        return (
                            <tr key={holding.stockId}>
                                <td>
                                    <Link to={`/stock/list/${holding.stockId}`} className="assets-table__name">
                                        {holding.name}
                                    </Link>
                                </td>
                                <td>{holding.quantity}주</td>
                                <td className={isProfit ? "is-up" : "is-down"}>
                                    {isProfit ? "+" : ""}
                                    {holding.evaluationPnl.toLocaleString()}원
                                </td>
                                <td>{holding.evaluationAmount.toLocaleString()}원</td>
                                <td>{holding.currentPrice.toLocaleString()}원</td>
                                <td className={isProfit ? "is-up" : "is-down"}>
                                    {isProfit ? "+" : ""}
                                    {holding.evaluationReturnRate.toFixed(2)}%
                                </td>
                                <td>{holding.purchaseAmount.toLocaleString()}원</td>
                                <td>{holding.averagePrice.toLocaleString()}원</td>
                            </tr>
                        );
                    })}
                </tbody>
            </table>
        </div>
    );
}
