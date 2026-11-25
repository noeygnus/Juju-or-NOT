import { useEffect, useState } from "react";
import { getDailyPnl, type DailyPnl } from "../api/dailyPnl";
import { getTransactions } from "../api/transactions";
import "./PnlCalendar.css";

interface PnlCalendarProps {
    selectedDate: string | null;
    onSelectDate: (date: string) => void;
}

const WEEKDAYS = ["일", "월", "화", "수", "목", "금", "토"];

function pad(value: number) {
    return String(value).padStart(2, "0");
}

function toYearMonth(year: number, month: number) {
    return `${year}-${pad(month + 1)}`;
}

/** 좁은 셀 안에 다 들어가도록 만원 단위로 축약 (예: 25600 -> "2.6만") */
function formatCellAmount(amount: number) {
    if (amount === 0) return "0원";
    const sign = amount > 0 ? "+" : "-";
    const abs = Math.abs(amount);
    if (abs >= 10000) return `${sign}${(abs / 10000).toFixed(1)}만`;
    return `${sign}${abs.toLocaleString()}`;
}

function pnlLevel(amount: number): "strong-up" | "up" | "neutral" | "down" | "strong-down" {
    if (amount >= 100000) return "strong-up";
    if (amount > 0) return "up";
    if (amount === 0) return "neutral";
    if (amount > -100000) return "down";
    return "strong-down";
}

export function PnlCalendar({ selectedDate, onSelectDate }: PnlCalendarProps) {
    const today = new Date();
    const [viewYear, setViewYear] = useState(today.getFullYear());
    const [viewMonth, setViewMonth] = useState(today.getMonth());
    const [pnlByDate, setPnlByDate] = useState<Map<string, DailyPnl>>(new Map());
    const [datesWithTx, setDatesWithTx] = useState<Set<string>>(new Set());

    const todayStr = `${today.getFullYear()}-${pad(today.getMonth() + 1)}-${pad(today.getDate())}`;

    useEffect(() => {
        let cancelled = false;
        const yearMonth = toYearMonth(viewYear, viewMonth);
        getDailyPnl(yearMonth).then((next) => {
            if (!cancelled) setPnlByDate(new Map(next.map((item) => [item.date, item])));
        });
        getTransactions().then((items) => {
            if (!cancelled) {
                setDatesWithTx(
                    new Set(
                        items
                            .filter((tx) => tx.type !== "GAME_REWARD" && tx.occurredAt.startsWith(yearMonth))
                            .map((tx) => tx.occurredAt.slice(0, 10)),
                    ),
                );
            }
        });
        return () => {
            cancelled = true;
        };
    }, [viewYear, viewMonth]);

    const firstDay = new Date(viewYear, viewMonth, 1);
    const daysInMonth = new Date(viewYear, viewMonth + 1, 0).getDate();
    const leadingBlanks = firstDay.getDay();
    const cells: (number | null)[] = [
        ...Array.from({ length: leadingBlanks }, () => null),
        ...Array.from({ length: daysInMonth }, (_, index) => index + 1),
    ];
    while (cells.length % 7 !== 0) cells.push(null);

    const goToMonth = (offset: number) => {
        const next = new Date(viewYear, viewMonth + offset, 1);
        setViewYear(next.getFullYear());
        setViewMonth(next.getMonth());
    };

    const goToToday = () => {
        setViewYear(today.getFullYear());
        setViewMonth(today.getMonth());
    };

    return (
        <section className="pnl-calendar" aria-label="일별 손익 캘린더">
            <div className="pnl-calendar__header">
                <h2>일별 손익 캘린더</h2>
                <div className="pnl-calendar__nav">
                    <button type="button" onClick={() => goToMonth(-1)} aria-label="이전 달">
                        &lt;
                    </button>
                    <span className="pnl-calendar__label">
                        {viewYear}년 {viewMonth + 1}월
                    </span>
                    <button type="button" onClick={() => goToMonth(1)} aria-label="다음 달">
                        &gt;
                    </button>
                    <button type="button" className="pnl-calendar__today" onClick={goToToday}>
                        오늘
                    </button>
                </div>
            </div>

            <div className="pnl-calendar__grid pnl-calendar__grid--head">
                {WEEKDAYS.map((day) => (
                    <div key={day} className="pnl-calendar__weekday">
                        {day}
                    </div>
                ))}
            </div>

            <div className="pnl-calendar__grid">
                {cells.map((day, index) => {
                    if (day === null) return <div key={`blank-${index}`} className="pnl-calendar__cell is-empty" />;

                    const date = `${toYearMonth(viewYear, viewMonth)}-${pad(day)}`;
                    const isFuture = date > todayStr;
                    const pnl = isFuture ? undefined : pnlByDate.get(date);
                    const level = pnl ? pnlLevel(pnl.amount) : "neutral";
                    const isSelected = date === selectedDate;
                    const hasTx = !isFuture && datesWithTx.has(date);

                    return (
                        <button
                            type="button"
                            key={date}
                            className={`pnl-calendar__cell is-${level}${isSelected ? " is-selected" : ""}${isFuture ? " is-future" : ""}`}
                            onClick={() => onSelectDate(date)}
                            disabled={isFuture}
                        >
                            {hasTx && <span className="pnl-calendar__dot" aria-label="거래 내역 있음" />}
                            <span className="pnl-calendar__day">{day}</span>
                            {pnl && (
                                <span className="pnl-calendar__amount">{formatCellAmount(pnl.amount)}</span>
                            )}
                        </button>
                    );
                })}
            </div>

            <div className="pnl-calendar__legend">
                <span className="pnl-calendar__legend-label">ⓘ 일별 손익 기준</span>
                <span>
                    <i className="is-strong-up" />10만 이상
                </span>
                <span>
                    <i className="is-up" />1만~10만
                </span>
                <span>
                    <i className="is-neutral" />0원
                </span>
                <span>
                    <i className="is-down" />-1만~-10만
                </span>
                <span>
                    <i className="is-strong-down" />-10만 이하
                </span>
            </div>
        </section>
    );
}
