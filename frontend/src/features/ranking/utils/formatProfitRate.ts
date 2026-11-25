export interface ProfitRateDisplay {
    className: "is-up" | "is-down" | "is-neutral";
    text: string;
}

export function formatProfitRate(profitRate: number): ProfitRateDisplay {
    const roundedRate = Number(profitRate.toFixed(2));

    return {
        className: roundedRate > 0 ? "is-up" : roundedRate < 0 ? "is-down" : "is-neutral",
        text: `${roundedRate > 0 ? "+" : ""}${roundedRate.toFixed(2)}%`,
    };
}
