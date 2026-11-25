import {
    AreaSeries,
    createChart,
    type IChartApi,
    type ISeriesApi,
    type UTCTimestamp,
} from "lightweight-charts";
import { useEffect, useRef, useState } from "react";
import { getAllInvestmentRankings } from "../api/investmentRanking";
import { getMyRankingTrend, type RankingTrendPoint } from "../api/rankingTrend";
import { readThemeColor } from "../../../shared/lib/theme";
import "./RankingTrendChart.css";

function toTimestamp(date: string): UTCTimestamp {
    return (new Date(`${date}T00:00:00Z`).getTime() / 1000) as UTCTimestamp;
}

function formatTickDate(time: UTCTimestamp): string {
    const date = new Date(time * 1000);
    const month = String(date.getUTCMonth() + 1).padStart(2, "0");
    const day = String(date.getUTCDate()).padStart(2, "0");
    return `${month}/${day}`;
}

export function RankingTrendChart() {
    const containerRef = useRef<HTMLDivElement>(null);
    const chartRef = useRef<IChartApi | null>(null);
    const seriesRef = useRef<ISeriesApi<"Area"> | null>(null);
    const [points, setPoints] = useState<RankingTrendPoint[]>([]);
    const [totalUsers, setTotalUsers] = useState(2);

    useEffect(() => {
        let cancelled = false;
        getMyRankingTrend("amount").then((next) => {
            if (!cancelled) setPoints(next);
        });
        // y축을 전체 참가자 기준(1위~전체 인원)으로 고정한다 — 랭킹 리스트(RankingTable)와 같은 값을
        // 쓰도록 raw totalElements(0원 미거래 유저 포함) 대신 필터링 후 실제 목록 길이를 쓴다.
        getAllInvestmentRankings("amount").then((result) => {
            if (!cancelled) setTotalUsers(Math.max(2, result.items.length));
        });
        return () => {
            cancelled = true;
        };
    }, []);

    useEffect(() => {
        if (!containerRef.current) return;

        const gridColor = readThemeColor("--color-surface-subtle", "#f4f7fa");
        const axisBorderColor = readThemeColor("--color-border", "#a9b7c6");

        const chart = createChart(containerRef.current, {
            height: 220,
            layout: {
                textColor: readThemeColor("--color-text-muted", "#3d4b5c"),
                background: { color: readThemeColor("--color-surface", "white") },
                attributionLogo: false,
            },
            grid: { vertLines: { color: gridColor }, horzLines: { color: gridColor } },
            timeScale: {
                borderColor: axisBorderColor,
                tickMarkFormatter: (time: UTCTimestamp) => formatTickDate(time),
            },
            rightPriceScale: { visible: false },
            leftPriceScale: {
                visible: true,
                borderColor: axisBorderColor,
                invertScale: true,
                scaleMargins: { top: 0, bottom: 0 },
            },
        });
        const series = chart.addSeries(AreaSeries, {
            lineColor: readThemeColor("--color-down", "#175bbc"),
            lineWidth: 2,
            topColor: "rgba(23, 91, 188, 0.28)",
            bottomColor: "rgba(23, 91, 188, 0.02)",
            priceScaleId: "left",
            priceFormat: {
                type: "custom",
                formatter: (price: number) => `${Math.max(1, Math.round(price))}위`,
                minMove: 1,
            },
        });
        chartRef.current = chart;
        seriesRef.current = series;

        const handleResize = () => {
            if (containerRef.current) {
                chart.applyOptions({ width: containerRef.current.clientWidth });
            }
        };
        handleResize();
        window.addEventListener("resize", handleResize);

        return () => {
            window.removeEventListener("resize", handleResize);
            chart.remove();
            chartRef.current = null;
            seriesRef.current = null;
        };
    }, []);

    useEffect(() => {
        if (!seriesRef.current || !chartRef.current || points.length === 0) return;
        const series = seriesRef.current;

        series.setData(
            points.map((p) => ({ time: toTimestamp(p.date), value: Math.max(1, p.rank) })),
        );
        chartRef.current.timeScale().fitContent();

        // autoscale/margin이 invertScale과 얽혀 예측 못 하게 동작해서, 순위축 범위를 직접 고정한다.
        // 전체 참가자 기준으로 1위~전체 인원수를 축 범위로 고정(내 기간별 최고/최저 순위가 아니라).
        const priceScale = chartRef.current.priceScale("left");
        priceScale.setAutoScale(false);
        priceScale.setVisibleRange({ from: 1, to: totalUsers });
    }, [points, totalUsers]);

    const latest = points[points.length - 1];

    return (
        <section className="ranking-trend-chart" aria-label="나의 랭킹 변동">
            <div className="ranking-trend-chart__header">
                <div className="ranking-trend-chart__title">
                    <h2>나의 랭킹 변동</h2>
                    <span className="ranking-trend-chart__info" tabIndex={0}>
                        <span className="ranking-trend-chart__info-icon" aria-hidden="true">
                            !
                        </span>
                        <span className="ranking-trend-chart__tooltip" role="tooltip">
                            장 마감 시간(18:00)을 기준으로 산정됩니다.
                        </span>
                    </span>
                </div>
            </div>

            <div className="ranking-trend-chart__chart-wrap">
                <div ref={containerRef} className="ranking-trend-chart__chart" />
                {latest && (
                    <span className="ranking-trend-chart__badge">{Math.max(1, latest.rank)}위</span>
                )}
            </div>

            <p className="ranking-trend-chart__note">※ 최근 7일 기준</p>
        </section>
    );
}
