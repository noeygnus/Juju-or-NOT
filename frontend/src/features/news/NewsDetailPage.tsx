import { useEffect, useState } from "react";
import { Link, useParams } from "react-router";
import { OPEN_CHATBOT_EVENT } from "../chatbot/ChatbotButton";
import { trackEvent } from "../../shared/lib/analytics";
import { getIssueDetail, type NewsIssueDetail } from "./api/newsBriefing";
import "./NewsDetailPage.css";

export function NewsDetailPage() {
    const { issueId } = useParams<{ issueId: string }>();
    const [detail, setDetail] = useState<NewsIssueDetail | null | undefined>(undefined);

    useEffect(() => {
        if (!issueId) return;
        let cancelled = false;
        getIssueDetail(issueId).then((next) => {
            if (!cancelled) {
                setDetail(next);
                if (next) trackEvent("news_detail_view", { issue_id: issueId });
            }
        });
        return () => {
            cancelled = true;
        };
    }, [issueId]);

    if (detail === undefined) return null;

    if (detail === null) {
        return (
            <section className="panel news-detail-page">
                <p className="eyebrow">뉴스</p>
                <h1>이슈를 찾을 수 없어요</h1>
                <Link className="button" to="/news">뉴스로 돌아가기</Link>
            </section>
        );
    }

    return (
        <section className="news-detail-page" aria-label="이슈 상세">
            <Link to="/news" className="news-detail-page__back">← 뉴스로 돌아가기</Link>

            <p className="news-detail-page__eyebrow">AI · {detail.gameDate}</p>
            <h1 className="news-detail-page__title">{detail.title}</h1>

            <div className="news-detail-page__block">
                <h2>요약</h2>
                <ul>
                    {detail.summaryPoints.map((point) => (
                        <li key={point}>{point}</li>
                    ))}
                </ul>
            </div>

            {detail.sections.map((section) => (
                <div className="news-detail-page__block" key={section.sectionOrder}>
                    <h2>{section.title}</h2>
                    <p>{section.content}</p>
                </div>
            ))}

            <div className="news-detail-page__block">
                <h2>오늘의 키워드</h2>
                <div className="news-detail-page__keywords">
                    {detail.keywords.map((keyword) => (
                        <span key={keyword}>#{keyword}</span>
                    ))}
                </div>
            </div>

            <div className="news-detail-page__block">
                <div className="news-detail-page__articles-card">
                    <h2>
                        출처 및 기사 원문 보기{" "}
                        <span className="news-detail-page__articles-count">({detail.articles.length})</span>
                    </h2>
                    <ul className="news-detail-page__articles">
                        {detail.articles.map((article) => (
                            <li key={article.articleRank}>
                                <span className="news-detail-page__article-rank" aria-hidden="true">
                                    •
                                </span>
                                <a
                                    href={article.originalUrl}
                                    target="_blank"
                                    rel="noreferrer"
                                    onClick={() => trackEvent("news_article_click", {
                                        issue_id: detail.issueId,
                                        article_rank: article.articleRank,
                                        publisher: article.publisher,
                                    })}
                                >
                                    {article.displayTitle}
                                </a>
                                <span className="news-detail-page__article-meta">
                                    {article.publisher} · {article.publishedDate}
                                </span>
                            </li>
                        ))}
                    </ul>
                </div>
            </div>

            <div className="news-detail-page__actions">
                <button
                    type="button"
                    className="news-detail-page__action news-detail-page__action--chatbot"
                    onClick={() => {
                        window.dispatchEvent(
                            new CustomEvent(OPEN_CHATBOT_EVENT, {
                                detail: { prefill: `${detail.title}에 대해 더 알려줘` },
                            }),
                        );
                    }}
                >
                    🤖 챗봇에 물어보러 가기
                </button>
                <Link to="/stock/list" className="news-detail-page__action news-detail-page__action--stock">
                    📈 주식하러 가기
                </Link>
            </div>
        </section>
    );
}
