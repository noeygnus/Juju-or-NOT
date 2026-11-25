import {
    AreaSeries,
    CandlestickSeries,
    createChart,
    TickMarkType,
    type IChartApi,
    type ISeriesApi,
    type MouseEventParams,
    type Time,
    type UTCTimestamp,
} from "lightweight-charts";
import { useCallback, useEffect, useRef, useState, type ReactElement } from "react";
import { trackEvent } from "../../../shared/lib/analytics";
import {
    getStockChart,
    getStockDetail,
    type ChartInterval,
    type ChartPeriod,
    type StockChartPoint,
    type StockDetail,
} from "../api/stockDetail";
import { subscribeTopic } from "../api/socketClient";
import { readThemeColor } from "../../../shared/lib/theme";
import { OrderForm } from "./OrderForm";
import "./StockDetailPanel.css";

interface StockDetailPanelProps {
    stockId: number;
}

interface StockDetailPriceEvent {
    stockId: number;
    currentPrice: number;
    changeAmount: number;
    changeRate: number;
    highPrice: number;
    lowPrice: number;
    volume: number;
}

const PERIOD_INTERVALS: Record<ChartPeriod, ChartInterval[]> = {
    day: [1, 3, 15],
    week: [60, 0],
};

const INTERVAL_LABELS: Record<ChartInterval, string> = {
    1: "1분",
    3: "3분",
    15: "15분",
    60: "60분",
    0: "1일",
};

type ChartType = "candlestick" | "area";

/** 캔들/영역 셀렉트 옵션 앞에 붙는 작은 아이콘. 상승/하락 색상 토큰을 그대로 재사용한다. */
function CandleTypeIcon() {
    return (
        <svg className="stock-detail-panel__chart-type-icon" viewBox="0 0 14 14" aria-hidden="true">
            <line x1="4" y1="1" x2="4" y2="13" stroke="currentColor" strokeWidth="1" style={{ color: "var(--color-up)" }} />
            <rect x="2.5" y="4" width="3" height="6" rx="0.5" style={{ fill: "var(--color-up)" }} />
            <line x1="10" y1="2" x2="10" y2="12" stroke="currentColor" strokeWidth="1" style={{ color: "var(--color-down)" }} />
            <rect x="8.5" y="6" width="3" height="4" rx="0.5" style={{ fill: "var(--color-down)" }} />
        </svg>
    );
}

function AreaTypeIcon() {
    return (
        <svg className="stock-detail-panel__chart-type-icon" viewBox="0 0 14 14" aria-hidden="true">
            <path
                d="M1 10 L4 6 L7 8 L10 3 L13 5 L13 12 L1 12 Z"
                style={{ fill: "var(--color-primary)", opacity: 0.18 }}
            />
            <path
                d="M1 10 L4 6 L7 8 L10 3 L13 5"
                fill="none"
                style={{ stroke: "var(--color-primary)" }}
                strokeWidth="1.4"
                strokeLinecap="round"
                strokeLinejoin="round"
            />
        </svg>
    );
}

const CHART_TYPE_OPTIONS: { value: ChartType; label: string; icon: () => ReactElement }[] = [
    { value: "candlestick", label: "캔들", icon: CandleTypeIcon },
    { value: "area", label: "영역", icon: AreaTypeIcon },
];

/** 진행 중인 분봉이 매 초 갱신되므로, 완성된 최신 봉을 놓치지 않도록 주기적으로 다시 조회한다. */
const CHART_POLL_INTERVAL_MS = 15_000;
/** 기본으로 보여줄 최근 봉 개수. 화면 스샷 기준 이 정도 개수일 때 봉이 적당히 굵게 보인다. */
const DEFAULT_VISIBLE_CANDLES = 45;
const KOREA_TIME_PARTS_FORMATTER = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Seoul",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
});

function getKoreaTimeParts(time: Time) {
    if (typeof time !== "number") return null;

    const parts = KOREA_TIME_PARTS_FORMATTER.formatToParts(new Date(time * 1000));
    const part = (type: Intl.DateTimeFormatPartTypes) =>
        parts.find((item) => item.type === type)?.value ?? "";

    return {
        year: part("year"),
        month: part("month"),
        day: part("day"),
        hour: part("hour"),
        minute: part("minute"),
    };
}

function formatKoreaChartTick(time: Time, tickMarkType: TickMarkType): string | null {
    const parts = getKoreaTimeParts(time);
    if (!parts) return null;

    if (tickMarkType === TickMarkType.Year) return parts.year;
    if (tickMarkType === TickMarkType.Month) return `${parts.month}월`;
    if (tickMarkType === TickMarkType.DayOfMonth) return `${parts.month}/${parts.day}`;
    return `${parts.hour}:${parts.minute}`;
}

function formatKoreaChartTime(time: Time): string {
    const parts = getKoreaTimeParts(time);
    if (!parts) return String(time);
    return `${parts.year}.${parts.month}.${parts.day} ${parts.hour}:${parts.minute}`;
}

const KOREA_WEEKDAY_FORMATTER = new Intl.DateTimeFormat("ko-KR", {
    timeZone: "Asia/Seoul",
    weekday: "short",
});

function formatKoreaTooltipTime(time: Time): string {
    const parts = getKoreaTimeParts(time);
    if (!parts || typeof time !== "number") return String(time);
    const weekday = KOREA_WEEKDAY_FORMATTER.format(new Date(time * 1000));
    return `${parts.year}.${parts.month}.${parts.day}(${weekday}) ${parts.hour}:${parts.minute}`;
}

interface ChartTooltipState {
    x: number;
    y: number;
    containerWidth: number;
    bar: StockChartPoint;
}

function setDefaultChartRange(chart: IChartApi, candleCount: number) {
    const timeScale = chart.timeScale();
    if (candleCount <= DEFAULT_VISIBLE_CANDLES) {
        timeScale.fitContent();
        return;
    }

    timeScale.setVisibleLogicalRange({
        from: candleCount - DEFAULT_VISIBLE_CANDLES,
        to: candleCount,
    });
}

export function StockDetailPanel({ stockId }: StockDetailPanelProps) {
    const containerRef = useRef<HTMLDivElement>(null);
    const chartRef = useRef<IChartApi | null>(null);
    const seriesRef = useRef<ISeriesApi<"Candlestick"> | null>(null);
    const areaSeriesRef = useRef<ISeriesApi<"Area"> | null>(null);
    const [detail, setDetail] = useState<StockDetail | null>(null);
    const [period, setPeriod] = useState<ChartPeriod>("day");
    const [interval, setIntervalOption] = useState<ChartInterval>(1);
    const [chartType, setChartType] = useState<ChartType>("candlestick");
    const [isIntervalMenuOpen, setIsIntervalMenuOpen] = useState(false);
    const [isChartTypeMenuOpen, setIsChartTypeMenuOpen] = useState(false);
    const chartTypeDropdownRef = useRef<HTMLDivElement>(null);
    const [chartData, setChartData] = useState<StockChartPoint[]>([]);
    const [tooltip, setTooltip] = useState<ChartTooltipState | null>(null);
    const shouldFitContentRef = useRef(true);
    const trackedStockIdRef = useRef<number | null>(null);
    const intervalDropdownRef = useRef<HTMLDivElement>(null);
    // 실시간으로 갱신 중인 마지막 봉. 15초 폴링(setData)이 올 때마다 서버 값으로 리셋되어
    // 로컬 추정치가 드리프트되지 않게 한다.
    const liveBarRef = useRef<StockChartPoint | null>(null);
    // WS 구독 effect는 stockId에만 의존(재구독 방지)하므로, 최신 interval을 stale closure 없이
    // 읽기 위한 ref.
    const intervalRef = useRef<ChartInterval>(interval);
    // 크로스헤어(호버) 핸들러가 최신 봉 목록을 stale closure 없이 읽기 위한 ref.
    const chartDataRef = useRef<StockChartPoint[]>([]);

    const changePeriod = (nextPeriod: ChartPeriod) => {
        setPeriod(nextPeriod);
        setIntervalOption(PERIOD_INTERVALS[nextPeriod][0]);
        setIsIntervalMenuOpen(false);
    };

    const loadDetail = useCallback(() => {
        return getStockDetail(stockId).then((next) => {
            setDetail(next);
            return next;
        });
    }, [stockId]);

    useEffect(() => {
        let cancelled = false;
        loadDetail().then((next) => {
            if (!cancelled && trackedStockIdRef.current !== next.stockId) {
                trackedStockIdRef.current = next.stockId;
                trackEvent("stock_detail_view", { stock_id: next.stockId, stock_name: next.name });
            }
        }).catch(() => {
            if (!cancelled) setDetail(null);
        });
        return () => {
            cancelled = true;
        };
    }, [stockId, loadDetail]);

    useEffect(() => {
        intervalRef.current = interval;
    }, [interval]);

    useEffect(() => {
        chartDataRef.current = chartData;
    }, [chartData]);

    useEffect(() => {
        return subscribeTopic<StockDetailPriceEvent>(`/topic/stocks/${stockId}/price`, (event) => {
            setDetail((current) =>
                current
                    ? {
                          ...current,
                          price: event.currentPrice,
                          changeAmount: event.changeAmount,
                          changePercent: event.changeRate,
                          highPrice: event.highPrice,
                          lowPrice: event.lowPrice,
                          volume: event.volume,
                      }
                    : current,
            );

            // 일봉은 날짜 경계 계산이 더 복잡해지는 데 비해 실시간 갱신 체감 효과가 크지 않아 대상에서 제외.
            const currentInterval = intervalRef.current;
            if (currentInterval === 0) return;

            const series = seriesRef.current;
            const lastBar = liveBarRef.current;
            if (!series || !lastBar) return;

            const bucketSeconds = currentInterval * 60;
            const nowBucketStart = Math.floor(Date.now() / 1000 / bucketSeconds) * bucketSeconds;

            let nextBar: StockChartPoint;
            if (nowBucketStart === lastBar.time) {
                nextBar = {
                    ...lastBar,
                    high: Math.max(lastBar.high, event.currentPrice),
                    low: Math.min(lastBar.low, event.currentPrice),
                    close: event.currentPrice,
                };
            } else if (nowBucketStart > lastBar.time) {
                nextBar = {
                    time: nowBucketStart,
                    open: event.currentPrice,
                    high: event.currentPrice,
                    low: event.currentPrice,
                    close: event.currentPrice,
                    volume: 0,
                };
            } else {
                return; // 과거 시점 bucket(시계 오차 등) — 무시
            }

            liveBarRef.current = nextBar;
            series.update({
                time: nextBar.time as UTCTimestamp,
                open: nextBar.open,
                high: nextBar.high,
                low: nextBar.low,
                close: nextBar.close,
            });
            areaSeriesRef.current?.update({ time: nextBar.time as UTCTimestamp, value: nextBar.close });
        });
    }, [stockId]);

    useEffect(() => {
        let cancelled = false;
        shouldFitContentRef.current = true;
        const loadChart = () => {
            getStockChart(stockId, period, interval).then((next) => {
                if (!cancelled) setChartData(next);
            });
        };

        loadChart();
        const intervalId = window.setInterval(loadChart, CHART_POLL_INTERVAL_MS);
        return () => {
            cancelled = true;
            window.clearInterval(intervalId);
        };
    }, [stockId, period, interval]);

    useEffect(() => {
        if (!isIntervalMenuOpen) return;
        const handleClickOutside = (event: MouseEvent) => {
            if (!intervalDropdownRef.current?.contains(event.target as Node)) {
                setIsIntervalMenuOpen(false);
            }
        };
        document.addEventListener("mousedown", handleClickOutside);
        return () => document.removeEventListener("mousedown", handleClickOutside);
    }, [isIntervalMenuOpen]);

    useEffect(() => {
        if (!isChartTypeMenuOpen) return;
        const handleClickOutside = (event: MouseEvent) => {
            if (!chartTypeDropdownRef.current?.contains(event.target as Node)) {
                setIsChartTypeMenuOpen(false);
            }
        };
        document.addEventListener("mousedown", handleClickOutside);
        return () => document.removeEventListener("mousedown", handleClickOutside);
    }, [isChartTypeMenuOpen]);

    useEffect(() => {
        if (!containerRef.current) return;

        const gridColor = readThemeColor("--color-surface-subtle", "#f4f7fa");
        const borderColor = readThemeColor("--color-border", "#eef1f5");
        const upColor = readThemeColor("--color-up", "#e5484d");
        const downColor = readThemeColor("--color-down", "#175bbc");
        const primaryColor = readThemeColor("--color-primary", "#2b8cfe");

        const chart = createChart(containerRef.current, {
            height: 280,
            layout: {
                textColor: readThemeColor("--color-text-muted", "#6b7a8f"),
                fontSize: 14,
                background: { color: readThemeColor("--color-surface", "white") },
                attributionLogo: false,
            },
            grid: { vertLines: { color: gridColor }, horzLines: { color: gridColor } },
            localization: { timeFormatter: formatKoreaChartTime },
            timeScale: {
                borderColor,
                timeVisible: true,
                secondsVisible: false,
                tickMarkFormatter: formatKoreaChartTick,
            },
            rightPriceScale: { borderColor },
        });
        const series = chart.addSeries(CandlestickSeries, {
            upColor,
            downColor,
            borderVisible: false,
            wickUpColor: upColor,
            wickDownColor: downColor,
            priceFormat: { type: "price", precision: 0, minMove: 1 },
            visible: chartType === "candlestick",
        });
        const areaSeries = chart.addSeries(AreaSeries, {
            lineColor: primaryColor,
            topColor: "rgba(43, 140, 254, 0.28)",
            bottomColor: "rgba(43, 140, 254, 0.02)",
            lineWidth: 2,
            priceFormat: { type: "price", precision: 0, minMove: 1 },
            visible: chartType === "area",
        });
        chartRef.current = chart;
        seriesRef.current = series;
        areaSeriesRef.current = areaSeries;

        if (chartData.length > 0) {
            const candles = chartData.map((point) => ({ ...point, time: point.time as UTCTimestamp }));
            series.setData(candles);
            areaSeries.setData(candles.map((point) => ({ time: point.time, value: point.close })));
            liveBarRef.current = chartData[chartData.length - 1] ?? null;
            setDefaultChartRange(chart, chartData.length);
            shouldFitContentRef.current = false;
        }

        // 마운트 직후엔 컨테이너의 flex/grid 레이아웃이 아직 안 끝나 clientWidth가 0일 수 있어서,
        // window resize에만 의존하면 실제로 리사이즈가 일어나기 전까지 차트가 빈 채로 남는다.
        // ResizeObserver는 관찰 시작 시 현재 크기로 한 번 즉시 콜백을 호출해주므로 이 문제를 피할 수 있다.
        const resizeObserver = new ResizeObserver((entries) => {
            const width = entries[0]?.contentRect.width;
            if (width) chart.applyOptions({ width });
        });
        resizeObserver.observe(containerRef.current);

        // 캔들에 마우스를 올리면 그 시점의 OHLC/거래량/등락률을 보여주는 커스텀 툴팁.
        // 진행 중인 실시간 봉(liveBarRef)은 아직 chartData에 없을 수 있어 같이 확인한다.
        const handleCrosshairMove = (param: MouseEventParams<Time>) => {
            if (!param.point || typeof param.time !== "number") {
                setTooltip(null);
                return;
            }
            const time = param.time;
            const bar = liveBarRef.current?.time === time
                ? liveBarRef.current
                : (chartDataRef.current.find((point) => point.time === time) ?? null);
            if (!bar) {
                setTooltip(null);
                return;
            }
            setTooltip({
                x: param.point.x,
                y: param.point.y,
                containerWidth: containerRef.current?.clientWidth ?? 0,
                bar,
            });
        };
        chart.subscribeCrosshairMove(handleCrosshairMove);

        return () => {
            chart.unsubscribeCrosshairMove(handleCrosshairMove);
            resizeObserver.disconnect();
            chart.remove();
            chartRef.current = null;
            seriesRef.current = null;
            areaSeriesRef.current = null;
            setTooltip(null);
        };
        // detail이 null -> 값으로 바뀌는 시점(최초 로드 완료)에만 다시 실행되도록 boolean으로 의존.
        // detail 객체 자체를 넣으면 종목 바뀔 때마다 차트가 재생성돼서 기존 setData 갱신 방식과 어긋남.
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [detail !== null]);

    useEffect(() => {
        if (seriesRef.current && chartData.length > 0) {
            const candles = chartData.map((point) => ({ ...point, time: point.time as UTCTimestamp }));
            seriesRef.current.setData(candles);
            areaSeriesRef.current?.setData(candles.map((point) => ({ time: point.time, value: point.close })));
            // 폴링(서버 authoritative 값)이 올 때마다 실시간 추정치를 리셋해 드리프트를 막는다.
            liveBarRef.current = chartData[chartData.length - 1] ?? null;
            // 백그라운드 폴링 갱신에서는 기본 범위를 다시 적용하지 않아 사용자가 확대/이동한 뷰를 유지한다.
            if (shouldFitContentRef.current) {
                if (chartRef.current) setDefaultChartRange(chartRef.current, chartData.length);
                shouldFitContentRef.current = false;
            }
        }
    }, [chartData]);

    useEffect(() => {
        seriesRef.current?.applyOptions({ visible: chartType === "candlestick" });
        areaSeriesRef.current?.applyOptions({ visible: chartType === "area" });
    }, [chartType]);

    if (!detail) return null;

    const isUp = detail.changePercent >= 0;

    return (
        <div className="stock-detail-column">
        <section className="stock-detail-panel" aria-label="종목 상세">
            <div className="stock-detail-panel__header">
                <div className="stock-detail-panel__title-block">
                    <div className="stock-detail-panel__name-row">
                        <h2>{detail.name}</h2>
                        <span className="stock-detail-panel__code">{detail.stockCode}</span>
                    </div>
                    <div className="stock-detail-panel__price">
                        <p className="stock-detail-panel__price-value">{detail.price.toLocaleString()}원</p>
                        <p className={`stock-detail-panel__change${isUp ? " is-up" : " is-down"}`}>
                            {isUp ? "+" : ""}
                            {detail.changePercent.toFixed(2)}%
                        </p>
                    </div>
                </div>

                <div className="stock-detail-panel__stats">
                    <div>
                        <p className="stock-detail-panel__stat-label">시가</p>
                        <p className="stock-detail-panel__stat-value">{detail.openPrice.toLocaleString()}원</p>
                    </div>
                    <div>
                        <p className="stock-detail-panel__stat-label">고가</p>
                        <p className="stock-detail-panel__stat-value is-up">{detail.highPrice.toLocaleString()}원</p>
                    </div>
                    <div>
                        <p className="stock-detail-panel__stat-label">저가</p>
                        <p className="stock-detail-panel__stat-value is-down">{detail.lowPrice.toLocaleString()}원</p>
                    </div>
                    <div>
                        <p className="stock-detail-panel__stat-label">거래량</p>
                        <p className="stock-detail-panel__stat-value">{detail.volume.toLocaleString()}</p>
                    </div>
                </div>
            </div>

            <div className="stock-detail-panel__chart-divider" aria-hidden="true" />

            <div className="stock-detail-panel__chart-tabs">
                <div className="stock-detail-panel__interval-dropdown" ref={intervalDropdownRef}>
                    <button
                        type="button"
                        className="stock-detail-panel__interval-trigger"
                        onClick={() => setIsIntervalMenuOpen((open) => !open)}
                        aria-haspopup="listbox"
                        aria-expanded={isIntervalMenuOpen}
                    >
                        {INTERVAL_LABELS[interval]}
                    </button>
                    {isIntervalMenuOpen && (
                        <ul className="stock-detail-panel__interval-menu" role="listbox">
                            {PERIOD_INTERVALS[period].map((option) => (
                                <li key={option}>
                                    <button
                                        type="button"
                                        role="option"
                                        aria-selected={interval === option}
                                        className={`stock-detail-panel__interval-option${interval === option ? " is-active" : ""}`}
                                        onClick={() => {
                                            setIntervalOption(option);
                                            setIsIntervalMenuOpen(false);
                                        }}
                                    >
                                        {INTERVAL_LABELS[option]}
                                    </button>
                                </li>
                            ))}
                        </ul>
                    )}
                </div>

                <div className="stock-detail-panel__tab-group">
                    <button
                        type="button"
                        className={`stock-detail-panel__tab${period === "day" ? " is-active" : ""}`}
                        onClick={() => changePeriod("day")}
                    >
                        일
                    </button>
                    <button
                        type="button"
                        className={`stock-detail-panel__tab${period === "week" ? " is-active" : ""}`}
                        onClick={() => changePeriod("week")}
                    >
                        주
                    </button>
                </div>

                <div
                    className="stock-detail-panel__interval-dropdown stock-detail-panel__chart-type-group"
                    ref={chartTypeDropdownRef}
                >
                    <button
                        type="button"
                        className="stock-detail-panel__interval-trigger"
                        onClick={() => setIsChartTypeMenuOpen((open) => !open)}
                        aria-haspopup="listbox"
                        aria-expanded={isChartTypeMenuOpen}
                    >
                        {(() => {
                            const current = CHART_TYPE_OPTIONS.find((option) => option.value === chartType)!;
                            const CurrentIcon = current.icon;
                            return (
                                <>
                                    <CurrentIcon />
                                    {current.label}
                                </>
                            );
                        })()}
                    </button>
                    {isChartTypeMenuOpen && (
                        <ul className="stock-detail-panel__interval-menu" role="listbox">
                            {CHART_TYPE_OPTIONS.map((option) => {
                                const Icon = option.icon;
                                return (
                                    <li key={option.value}>
                                        <button
                                            type="button"
                                            role="option"
                                            aria-selected={chartType === option.value}
                                            className={`stock-detail-panel__interval-option${chartType === option.value ? " is-active" : ""}`}
                                            onClick={() => {
                                                setChartType(option.value);
                                                setIsChartTypeMenuOpen(false);
                                            }}
                                        >
                                            <Icon />
                                            {option.label}
                                        </button>
                                    </li>
                                );
                            })}
                        </ul>
                    )}
                </div>
            </div>

            <div className="stock-detail-panel__chart-wrap">
                <div ref={containerRef} className="stock-detail-panel__chart" />

                {tooltip && (() => {
                    const { bar } = tooltip;
                    const changeRate = bar.open > 0 ? ((bar.close - bar.open) / bar.open) * 100 : 0;
                    const isUpBar = changeRate >= 0;
                    const onRightHalf = tooltip.x > tooltip.containerWidth / 2;

                    return (
                        <div
                            className="stock-detail-panel__tooltip"
                            style={onRightHalf
                                ? { right: tooltip.containerWidth - tooltip.x + 12, top: tooltip.y }
                                : { left: tooltip.x + 12, top: tooltip.y }}
                        >
                            <p className="stock-detail-panel__tooltip-time">{formatKoreaTooltipTime(bar.time as UTCTimestamp)}</p>
                            <dl className="stock-detail-panel__tooltip-rows">
                                <div><dt>시작</dt><dd>{bar.open.toLocaleString()}원</dd></div>
                                <div><dt>마지막</dt><dd>{bar.close.toLocaleString()}원</dd></div>
                                <div><dt>최고</dt><dd>{bar.high.toLocaleString()}원</dd></div>
                                <div><dt>최저</dt><dd>{bar.low.toLocaleString()}원</dd></div>
                                <div><dt>거래량</dt><dd>{bar.volume.toLocaleString()}</dd></div>
                                <div>
                                    <dt>등락률</dt>
                                    <dd className={isUpBar ? "is-up" : "is-down"}>
                                        {isUpBar ? "+" : ""}
                                        {changeRate.toFixed(2)}%
                                    </dd>
                                </div>
                            </dl>
                        </div>
                    );
                })()}
            </div>

        </section>

            <OrderForm
                key={stockId}
                stockId={stockId}
                name={detail.name}
                currentPrice={detail.price}
                holding={detail.holding}
                onFilled={loadDetail}
            />
        </div>
    );
}
