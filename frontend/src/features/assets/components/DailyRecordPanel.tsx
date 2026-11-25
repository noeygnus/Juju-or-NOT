import { useEffect, useState } from "react";
import { Link } from "react-router";
import { getDailyPnl, type DailyPnl } from "../api/dailyPnl";
import { getTransactions, type Transaction, type TransactionType } from "../api/transactions";
import "./DailyRecordPanel.css";

interface DailyRecordPanelProps {
    date: string;
    onClose: () => void;
}

const WEEKDAYS = ["일", "월", "화", "수", "목", "금", "토"];

const TYPE_LABEL: Record<TransactionType, string> = {
    BUY: "매수",
    SELL: "매도",
    GAME_REWARD: "게임 보상",
};

export function DailyRecordPanel({ date, onClose }: DailyRecordPanelProps) {
    const [pnl, setPnl] = useState<DailyPnl | null>(null);
    const [transactions, setTransactions] = useState<Transaction[]>([]);

    useEffect(() => {
        let cancelled = false;
        const yearMonth = date.slice(0, 7);
        getDailyPnl(yearMonth).then((items) => {
            if (!cancelled) setPnl(items.find((item) => item.date === date) ?? null);
        });
        getTransactions({ date }).then((items) => {
            if (!cancelled) {
                setTransactions(items.filter((transaction) => transaction.type !== "GAME_REWARD"));
            }
        });
        return () => {
            cancelled = true;
        };
    }, [date]);

    const [, monthStr, dayStr] = date.split("-");
    const weekday = WEEKDAYS[new Date(date).getDay()];
    const isProfit = (pnl?.amount ?? 0) >= 0;

    return (
        <section className="daily-record-panel" aria-label="선택한 날짜의 투자 기록">
            <div className="daily-record-panel__header">
                <h2>
                    {Number(monthStr)}월 {Number(dayStr)}일 ({weekday}) 투자 기록
                </h2>
                <button type="button" className="daily-record-panel__close" onClick={onClose} aria-label="닫기">
                    ×
                </button>
            </div>

            {pnl && (
                <div className="daily-record-panel__stats">
                    <div className="daily-record-panel__stat-row">
                        <p className="daily-record-panel__stat-label">일 손익</p>
                        <p className={`daily-record-panel__stat-value${isProfit ? " is-up" : " is-down"}`}>
                            {isProfit ? "+" : ""}
                            {pnl.amount.toLocaleString()}원
                        </p>
                    </div>
                </div>
            )}

            <p className="daily-record-panel__sub-label">매수/매도한 종목 ({transactions.length})</p>

            {transactions.length === 0 ? (
                <p className="assets-table__empty">이 날은 거래한 종목이 없어요.</p>
            ) : (
                <table className="assets-table">
                    <thead>
                        <tr>
                            <th>종목명</th>
                            <th>구분</th>
                            <th>체결수량</th>
                            <th>체결단가</th>
                            <th>체결금액</th>
                        </tr>
                    </thead>
                    <tbody>
                        {transactions.map((tx) => (
                            <tr key={tx.transactionId}>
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
            )}
        </section>
    );
}
