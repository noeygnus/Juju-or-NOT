export interface MarketBrief {
    oneLineSummary: string;
}

export interface MarketBriefing {
    type: "morning" | "afternoon";
    publishedAtLabel: string;
    marketBrief: MarketBrief;
    summaryPoints: string[];
}

/** 백엔드/AI 브리핑 API가 아직 없어 더미로 응답한다. */
export async function getLatestBriefing(): Promise<MarketBriefing> {
    return {
        type: "morning",
        publishedAtLabel: "2026.09.09 09:00",
        marketBrief: {
            oneLineSummary: "기술주 중심으로 상승 흐름 지속",
        },
        summaryPoints: [
            "미국 CPI 둔화 기대감이 다시 부각되며 기술주 중심의 매수세가 유입되고 있어요.",
            "특히 반도체, 2차전지 관련 종목에서 강한 상승 흐름이 나타나고 있어요.",
        ],
    };
}
