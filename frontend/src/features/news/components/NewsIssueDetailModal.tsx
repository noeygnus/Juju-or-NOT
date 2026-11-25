import { useEffect, useState } from "react";
import { Link } from "react-router";
import { OPEN_CHATBOT_EVENT } from "../../chatbot/ChatbotButton";
import { trackEvent } from "../../../shared/lib/analytics";
import { getCurrentSessionInfo, type GameSessionInfo } from "../api/gameSession";
import { getIssueDetail, type NewsIssueDetail } from "../api/newsBriefing";
import "../NewsDetailPage.css";
import "./NewsIssueDetailModal.css";

interface NewsIssueDetailModalProps {
    issueId: string;
    onClose: () => void;
}

const SECTION_ORDER_IMAGES: Record<number, string> = {
    1: "/assets/news/one.png",
    2: "/assets/news/two.png",
    3: "/assets/news/three.png",
};

export function NewsIssueDetailModal({ issueId, onClose }: NewsIssueDetailModalProps) {
    const [detail, setDetail] = useState<NewsIssueDetail | null | undefined>(undefined);
    const [sessionInfo, setSessionInfo] = useState<GameSessionInfo | null>(null);

    useEffect(() => {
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

    useEffect(() => {
        let cancelled = false;
        const loadSessionInfo = () => {
            getCurrentSessionInfo().then((next) => {
                if (!cancelled) setSessionInfo(next);
            });
        };

        loadSessionInfo();
        const intervalId = window.setInterval(loadSessionInfo, 60_000);
        return () => {
            cancelled = true;
            window.clearInterval(intervalId);
        };
    }, []);

    useEffect(() => {
        const handleEscape = (event: KeyboardEvent) => {
            if (event.key === "Escape") onClose();
        };
        document.addEventListener("keydown", handleEscape);
        return () => document.removeEventListener("keydown", handleEscape);
    }, [onClose]);

    return (
        <div className="news-issue-detail-modal__overlay" onClick={onClose}>
            <div
                className="news-issue-detail-modal__panel"
                role="dialog"
                aria-modal="true"
                aria-label="이슈 상세"
                onClick={(event) => event.stopPropagation()}
            >
                <button
                    type="button"
                    className="news-issue-detail-modal__close"
                    onClick={onClose}
                    aria-label="닫기"
                >
                    ✕
                </button>

                <div className="news-issue-detail-modal__scroll">
                {detail === undefined && (
                    <p role="status" className="news-issue-detail-modal__loading">불러오는 중...</p>
                )}

                {detail === null && (
                    <section className="news-detail-page">
                        <p className="news-detail-page__eyebrow">뉴스</p>
                        <h1 className="news-detail-page__title">이슈를 찾을 수 없어요</h1>
                    </section>
                )}

                {detail && (
                    <section className="news-detail-page" aria-label="이슈 상세">
                        {sessionInfo && (
                            <p className="news-issue-detail-modal__meta">
                                {sessionInfo.sessionNo === 0
                                    ? `${sessionInfo.gameDateLabel} ${sessionInfo.nowLabel} 마감 기준`
                                    : `${sessionInfo.gameDateLabel} · 현재 ${sessionInfo.sessionNo}번째 장`}
                            </p>
                        )}
                        <h1 className="news-detail-page__title">{detail.title}</h1>

                        <div className="news-detail-page__block news-issue-detail-modal__summary">
                            <h2>요약</h2>
                            <ul>
                                {detail.summaryPoints.map((point) => (
                                    <li key={point}>{point}</li>
                                ))}
                            </ul>
                        </div>

                        {detail.sections.map((section) => (
                            <div className="news-detail-page__block" key={section.sectionOrder}>
                                <h2>
                                    {SECTION_ORDER_IMAGES[section.sectionOrder] && (
                                        <img
                                            className="news-issue-detail-modal__section-image"
                                            src={SECTION_ORDER_IMAGES[section.sectionOrder]}
                                            alt=""
                                            aria-hidden="true"
                                        />
                                    )}
                                    {section.title}
                                </h2>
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
                                                {article.publisher}
                                            </span>
                                        </li>
                                    ))}
                                </ul>
                            </div>
                        </div>

                        <ul className="news-issue-detail-modal__disclaimer">
                            <li>
                                본 AI 브리핑은 생성형 AI를 활용하여 뉴스를 요약한 참고용 자료로, 기술상 오류 등에 의해 실제 내용과
                                차이가 발생할 수 있으니 반드시 원문을 확인해 주세요.
                            </li>
                            <li>
                                단순 참고용일 뿐 투자 제안 및 권유/종목 추천을 위해 작성된 것이 아니며, 투자 결과에 대한 법적
                                자료로 활용될 수 없습니다.
                            </li>
                            <li>
                                모든 투자판단과 결정의 최종 책임은 투자자 본인에게 있으며, 주주 될래말래는 투자 결과에 대한 법적인
                                책임을 지지 않습니다.
                            </li>
                        </ul>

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
                                    onClose();
                                }}
                            >
                                챗봇에 물어보러 가기
                            </button>
                            <Link to="/stock/list" className="news-detail-page__action news-detail-page__action--stock">
                                주식하러 가기
                            </Link>
                        </div>
                    </section>
                )}
                </div>
            </div>
        </div>
    );
}
