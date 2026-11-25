import { useEffect, useState } from "react";
import { useNavigate } from "react-router";
import { NewsIssueDetailModal } from "../../news/components/NewsIssueDetailModal";
import {
    getIssueDetail,
    getSessionBriefing,
    type NewsArticleRef,
} from "../../news/api/newsBriefing";
import { subscribeTopic } from "../api/socketClient";
import "./MarketBriefingCard.css";

interface MarketBriefingEvent {
    type: "MARKET_BRIEFING" | "MARKET_CLOSED" | "BRIEFING_NOT_FOUND";
    sentAt: string;
    data: {
        gameDate: string | null;
        sessionNo: number;
        oneLineSummary: string | null;
        issues: { issueRank: number; title: string; keywords: string[] }[];
    } | null;
}

interface BriefingArticle {
    issueId: string;
    articleRank: number;
    title: string;
    publisher: string;
}

function getArticleTitle(article: NewsArticleRef) {
    return article.originalTitle ?? article.original_title ?? article.displayTitle;
}

export function MarketBriefingCard() {
    const [event, setEvent] = useState<MarketBriefingEvent | null>(null);
    const [articles, setArticles] = useState<BriefingArticle[]>([]);
    const [selectedIssueId, setSelectedIssueId] = useState<string | null>(null);
    const navigate = useNavigate();

    useEffect(() => {
        let cancelled = false;
        let requestSequence = 0;

        const handleEvent = (next: MarketBriefingEvent) => {
            setEvent(next);
            const currentRequest = ++requestSequence;
            const sessionNo = next.data?.sessionNo;
            if (!sessionNo) {
                setArticles([]);
                return;
            }

            getSessionBriefing(sessionNo)
                .then(async (issues) => {
                    const ranks = new Set((next.data?.issues ?? []).map((issue) => issue.issueRank));
                    const topIssues = issues
                        .filter((issue) => ranks.has(issue.issueRank))
                        .sort((a, b) => a.issueRank - b.issueRank)
                        .slice(0, 3);
                    const details = await Promise.all(
                        topIssues.map(async (issue) => ({
                            issue,
                            detail: await getIssueDetail(issue.issueId),
                        })),
                    );

                    return details.flatMap(({ issue, detail }) => {
                        const article = detail?.articles[0];
                        if (!article) return [];
                        return [{
                            issueId: issue.issueId,
                            articleRank: article.articleRank,
                            title: getArticleTitle(article),
                            publisher: article.publisher,
                        }];
                    });
                })
                .then((nextArticles) => {
                    if (!cancelled && currentRequest === requestSequence) {
                        setArticles(nextArticles);
                    }
                })
                .catch(() => {
                    if (!cancelled && currentRequest === requestSequence) setArticles([]);
                });
        };

        const unsubscribeSnapshot = subscribeTopic<MarketBriefingEvent>(
            "/app/topic/news/market-briefing",
            handleEvent,
        );
        const unsubscribeBroadcast = subscribeTopic<MarketBriefingEvent>(
            "/topic/news/market-briefing",
            handleEvent,
        );
        return () => {
            cancelled = true;
            requestSequence += 1;
            unsubscribeSnapshot();
            unsubscribeBroadcast();
        };
    }, []);

    const data = event?.data;
    const isClosed = event?.type === "MARKET_CLOSED";
    const isMissing = event?.type === "BRIEFING_NOT_FOUND";

    return (
        <>
            <section className="market-briefing-card" aria-label="실시간 시장 브리핑">
            <div className="market-briefing-card__lead">
                <h2 className="market-briefing-card__title">실시간 시장 브리핑</h2>
                <p className="market-briefing-card__headline">
                    {isClosed
                        ? "현재 장이 마감되었습니다."
                        : isMissing
                            ? "현재 장 브리핑을 준비 중입니다"
                            : data?.oneLineSummary
                                ? `"${data.oneLineSummary}"`
                                : "실시간 시장 브리핑을 불러오는 중입니다"}
                </p>
            </div>

            <div className="market-briefing-card__news">
                <button
                    type="button"
                    className="market-briefing-card__news-heading"
                    onClick={() => navigate("/news")}
                >
                    주요 뉴스 <span aria-hidden="true">›</span>
                </button>

                {articles.length > 0 ? (
                    <ul className="market-briefing-card__articles">
                        {articles.map((article) => (
                            <li key={`${article.issueId}-${article.articleRank}`}>
                                <button
                                    type="button"
                                    className="market-briefing-card__article"
                                    onClick={() => setSelectedIssueId(article.issueId)}
                                >
                                    <span className="market-briefing-card__article-title">{article.title}</span>
                                    <span className="market-briefing-card__article-meta">
                                        {article.publisher}
                                    </span>
                                </button>
                            </li>
                        ))}
                    </ul>
                ) : (
                    <p className="market-briefing-card__empty">주요 뉴스를 불러오는 중입니다.</p>
                )}
            </div>
            </section>

            {selectedIssueId && (
                <NewsIssueDetailModal
                    issueId={selectedIssueId}
                    onClose={() => setSelectedIssueId(null)}
                />
            )}
        </>
    );
}
