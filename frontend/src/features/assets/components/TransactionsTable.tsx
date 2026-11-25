import { useEffect, useState } from "react";
import { Link } from "react-router";
import { ApiError } from "../../stock/api/httpClient";
import { getTransactions, type Transaction, type TransactionType } from "../api/transactions";
import { SearchInput } from "../../../shared/ui/SearchInput";

type TypeFilter = "all" | TransactionType;

const TYPE_OPTIONS: { value: TypeFilter; label: string }[] = [
    { value: "all", label: "전체" },
    { value: "BUY", label: "매수" },
    { value: "SELL", label: "매도" },
];

const TYPE_LABEL: Record<TransactionType, string> = {
    BUY: "매수",
    SELL: "매도",
    GAME_REWARD: "게임 보상",
};

const PAGE_SIZE = 10;

function formatDate(occurredAt: string) {
    return occurredAt.slice(0, 10);
}

export function TransactionsTable() {
    const [transactions, setTransactions] = useState<Transaction[]>([]);
    const [error, setError] = useState<unknown>(null);
    const [searchInput, setSearchInput] = useState("");
    const [search, setSearch] = useState("");
    const [type, setType] = useState<TypeFilter>("all");
    const [isTypeFilterOpen, setIsTypeFilterOpen] = useState(false);
    const [page, setPage] = useState(1);

    useEffect(() => {
        let cancelled = false;
        getTransactions()
            .then((next) => {
                if (!cancelled) {
                    setTransactions(next.filter((transaction) => transaction.type !== "GAME_REWARD"));
                }
            })
            .catch((err: unknown) => {
                if (!cancelled) {
                    console.error("거래 내역 조회 실패", err);
                    setError(err);
                }
            });
        return () => {
            cancelled = true;
        };
    }, []);

    const searchText = search.trim().toLowerCase();
    const filtered = transactions
        .filter((tx) => (type === "all" ? true : tx.type === type))
        .filter((tx) => (searchText ? (tx.stockName ?? "").toLowerCase().includes(searchText) : true));

    const pageCount = Math.max(1, Math.ceil(filtered.length / PAGE_SIZE));
    const currentPage = Math.min(page, pageCount);
    const items = filtered.slice((currentPage - 1) * PAGE_SIZE, currentPage * PAGE_SIZE);

    return (
        <>
            <div className="assets-table__controls">
                <SearchInput
                    className="assets-table__search-wrap"
                    value={searchInput}
                    onChange={setSearchInput}
                    onKeyDown={(event) => {
                        if (event.key !== "Enter") return;
                        setSearch(searchInput);
                        setPage(1);
                    }}
                    placeholder="종목명을 검색하세요 (Enter로 검색)"
                    ariaLabel="종목명 검색"
                />
                <select
                    className="assets-table__filter"
                    value={type}
                    onChange={(event) => {
                        setType(event.target.value as TypeFilter);
                        setPage(1);
                    }}
                    aria-label="거래 구분"
                >
                    {TYPE_OPTIONS.map((option) => (
                        <option key={option.value} value={option.value}>
                            {option.label}
                        </option>
                    ))}
                </select>
                <div className="assets-table__filter-menu">
                    <button
                        type="button"
                        className="assets-table__filter-custom"
                        onClick={() => setIsTypeFilterOpen((open) => !open)}
                        aria-expanded={isTypeFilterOpen}
                    >
                        {TYPE_OPTIONS.find((option) => option.value === type)?.label}
                    </button>
                    {isTypeFilterOpen && (
                        <div className="assets-table__filter-options">
                            {TYPE_OPTIONS.map((option) => (
                                <button
                                    key={option.value}
                                    type="button"
                                    className={option.value === type ? "is-active" : ""}
                                    onClick={() => {
                                        setType(option.value);
                                        setPage(1);
                                        setIsTypeFilterOpen(false);
                                    }}
                                >
                                    {option.label}
                                </button>
                            ))}
                        </div>
                    )}
                </div>
            </div>

            {error !== null ? (
                <p className="assets-table__empty">
                    {error instanceof ApiError ? error.message : "거래 내역을 불러오지 못했어요. 잠시 후 다시 시도해주세요."}
                </p>
            ) : items.length === 0 ? (
                <p className="assets-table__empty">
                    {transactions.length === 0 ? "거래 내역이 없어요." : "조건에 맞는 거래 내역이 없어요."}
                </p>
            ) : (
                <div className="assets-table__scroll">
                    <table className="assets-table">
                        <thead>
                            <tr>
                                <th>날짜</th>
                                <th>종목명</th>
                                <th>구분</th>
                                <th>체결수량</th>
                                <th>체결단가</th>
                                <th>체결금액</th>
                            </tr>
                        </thead>
                        <tbody>
                            {items.map((tx) => (
                                <tr key={tx.transactionId}>
                                    <td>{formatDate(tx.occurredAt)}</td>
                                    <td>
                                        {tx.stockId ? (
                                            <Link to={`/stock/list/${tx.stockId}`} className="assets-table__name">
                                                {tx.stockName}
                                            </Link>
                                        ) : (
                                            "-"
                                        )}
                                    </td>
                                    <td className={tx.type === "SELL" ? "is-down" : "is-up"}>{TYPE_LABEL[tx.type]}</td>
                                    <td>{tx.quantity ? `${tx.quantity}주` : "-"}</td>
                                    <td>{tx.executedPrice ? `${tx.executedPrice.toLocaleString()}원` : "-"}</td>
                                    <td>{(tx.transactionAmount ?? tx.rewardAmount ?? 0).toLocaleString()}원</td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                </div>
            )}

            {pageCount > 1 && (
                <div className="assets-table__pagination" aria-label="페이지 이동">
                    <button
                        type="button"
                        className="assets-table__page-arrow"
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
                            className={`assets-table__page-number${pageNumber === currentPage ? " is-active" : ""}`}
                            onClick={() => setPage(pageNumber)}
                        >
                            {pageNumber}
                        </button>
                    ))}
                    <button
                        type="button"
                        className="assets-table__page-arrow"
                        disabled={currentPage === pageCount}
                        onClick={() => setPage(currentPage + 1)}
                        aria-label="다음 페이지"
                    >
                        &gt;
                    </button>
                </div>
            )}
        </>
    );
}
