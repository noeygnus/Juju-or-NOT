import { useEffect, useRef, useState } from "react";
import { Link } from "react-router";
import { getSessionBriefing } from "../../news/api/newsBriefing";
import { NewsIssueDetailModal } from "../../news/components/NewsIssueDetailModal";
import {
    clearPendingSession,
    createBriefingSessionKey,
    getPendingSessionKey,
    markSessionPending,
} from "../api/localBriefingRead";
import { subscribeTopic } from "../api/socketClient";
import "./MarketOpenAlert.css";

interface MarketBriefingIssue {
    issueRank: number;
    title: string;
    keywords: string[];
}

interface MarketBriefingData {
    gameDayNo: number;
    sessionNo: number;
    gameDate: string | null;
    oneLineSummary: string | null;
    issues: MarketBriefingIssue[];
}

interface MarketBriefingEvent {
    type: "MARKET_BRIEFING" | "MARKET_CLOSED" | "BRIEFING_NOT_FOUND";
    sentAt: string;
    data: MarketBriefingData | null;
}

const PREVIEW_DATA: MarketBriefingData = {
    gameDayNo: 1,
    sessionNo: 3,
    gameDate: null,
    oneLineSummary: "주요 종목의 거래량이 늘며 시장의 변동성이 확대되고 있어요.",
    issues: [
        { issueRank: 1, title: "반도체 업종에 매수세가 집중되고 있어요", keywords: ["반도체", "거래량"] },
        { issueRank: 2, title: "금리 전망 변화에 금융주가 움직이고 있어요", keywords: ["금리", "금융"] },
        { issueRank: 3, title: "환율 상승이 수출주에 영향을 주고 있어요", keywords: ["환율", "수출"] },
    ],
};

const CURRENT_DATE_FORMATTER = new Intl.DateTimeFormat("ko-KR", {
    timeZone: "Asia/Seoul",
    year: "numeric",
    month: "long",
    day: "numeric",
});

export function MarketOpenAlert() {
    const [event, setEvent] = useState<MarketBriefingEvent | null>(null);
    const [pendingSessionKey, setPendingSessionKey] = useState(getPendingSessionKey);
    const [isPreviewDismissed, setIsPreviewDismissed] = useState(false);
    const [selectedIssueId, setSelectedIssueId] = useState<string | null>(null);
    const [loadingIssueRank, setLoadingIssueRank] = useState<number | null>(null);
    const [issueError, setIssueError] = useState("");
    const issueRequestIdRef = useRef(0);
    const currentSessionKeyRef = useRef<string | null>(null);
    const acknowledgeButtonRef = useRef<HTMLButtonElement>(null);

    useEffect(() => {
        const handleEvent = (next: MarketBriefingEvent) => {
            const nextData = next.type === "MARKET_BRIEFING" ? next.data : null;
            const nextSessionKey = nextData
                ? createBriefingSessionKey(nextData.gameDayNo, nextData.sessionNo)
                : null;

            if (nextSessionKey !== currentSessionKeyRef.current) {
                const previousSessionKey = currentSessionKeyRef.current;
                currentSessionKeyRef.current = nextSessionKey;
                issueRequestIdRef.current += 1;
                setSelectedIssueId(null);
                setLoadingIssueRank(null);
                setIssueError("");

                // 이 마운트에서 이미 한 번 세션을 관측한 뒤 바뀐 경우에만(=실시간으로 새 장이 열리는 걸
                // 목격) "읽어야 할 브리핑"으로 표시한다. 마운트 후 첫 이벤트(이미 진행 중인 장의 스냅샷)는
                // 기준점만 세팅하고 모달을 띄우지 않는다 — 그래야 진행 중인 장에 막 들어왔을 때 안 뜬다.
                if (previousSessionKey !== null && nextData !== null) {
                    setPendingSessionKey(markSessionPending(nextData.gameDayNo, nextData.sessionNo));
                }
            }
            setEvent(next);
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
            unsubscribeSnapshot();
            unsubscribeBroadcast();
        };
    }, []);

    const isPreview = import.meta.env.DEV
        && new URLSearchParams(window.location.search).get("marketPreview") === "briefing";
    const liveData = event?.type === "MARKET_BRIEFING" ? event.data : null;
    const data = isPreview ? PREVIEW_DATA : liveData;
    const isOpen = Boolean(data && (isPreview ? !isPreviewDismissed : pendingSessionKey !== null));
    const summaryText = data?.oneLineSummary ?? "새로운 장의 주요 시장 이슈를 확인해 보세요.";
    const prefersReducedMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

    // 브리핑 한 줄 요약을 타이핑되는 것처럼 한 글자씩 보여준다. 모달이 새로 열리거나 다른 세션의
    // 브리핑으로 바뀌면 처음부터 다시 재생한다 — 렌더링 중 ref와 비교해 리셋하는 편이(React가 권장하는
    // "다음 렌더 전에 state 조정하기" 패턴) setInterval을 매번 새로 걸었다 지우는 것보다 더 간단하다.
    const typedResetKeyRef = useRef<string | null>(null);
    const typedResetKey = `${data?.gameDayNo ?? ""}-${data?.sessionNo ?? ""}-${summaryText}`;
    const [typedLength, setTypedLength] = useState(0);
    if (isOpen && typedResetKeyRef.current !== typedResetKey) {
        typedResetKeyRef.current = typedResetKey;
        setTypedLength(0);
    }

    useEffect(() => {
        if (!isOpen) return;

        const previousOverflow = document.body.style.overflow;
        document.body.style.overflow = "hidden";
        acknowledgeButtonRef.current?.focus();

        return () => {
            document.body.style.overflow = previousOverflow;
        };
    }, [isOpen]);

    useEffect(() => {
        if (!isOpen || prefersReducedMotion) return;

        const intervalId = window.setInterval(() => {
            setTypedLength((prev) => {
                const next = prev + 1;
                if (next >= summaryText.length) {
                    window.clearInterval(intervalId);
                    return summaryText.length;
                }
                return next;
            });
        }, 35);

        return () => window.clearInterval(intervalId);
    }, [isOpen, summaryText, prefersReducedMotion]);

    const displayedSummaryLength = prefersReducedMotion ? summaryText.length : typedLength;

    if (!data || !isOpen) return null;

    const acknowledge = () => {
        if (isPreview) setIsPreviewDismissed(true);
        else clearPendingSession();
        setPendingSessionKey(null);
        setSelectedIssueId(null);
    };

    const openIssue = async (issue: MarketBriefingIssue) => {
        const requestId = ++issueRequestIdRef.current;
        setLoadingIssueRank(issue.issueRank);
        setIssueError("");

        try {
            const issues = await getSessionBriefing(data.sessionNo);
            if (requestId !== issueRequestIdRef.current) return;

            const matchedIssue = issues.find((candidate) => candidate.issueRank === issue.issueRank);
            if (!matchedIssue) {
                setIssueError("이슈 상세 정보를 찾을 수 없어요.");
                return;
            }
            setSelectedIssueId(matchedIssue.issueId);
        } catch {
            if (requestId === issueRequestIdRef.current) {
                setIssueError("이슈 상세 정보를 불러오지 못했어요. 잠시 후 다시 시도해 주세요.");
            }
        } finally {
            if (requestId === issueRequestIdRef.current) setLoadingIssueRank(null);
        }
    };

    const currentDate = CURRENT_DATE_FORMATTER.format(new Date());

    return (
        <>
            <div className="market-open-alert__overlay">
                <section
                    className="market-open-alert__panel"
                    role="dialog"
                    aria-modal="true"
                    aria-labelledby="market-open-alert-title"
                    aria-describedby="market-open-alert-summary"
                >
                    <header className="market-open-alert__header">
                        <div>
                            <p className="market-open-alert__eyebrow">{currentDate} · 실시간 시장 브리핑</p>
                            <h2 id="market-open-alert-title">{data.sessionNo}번째 장이 열렸어요!</h2>
                        </div>
                    </header>

                    <p id="market-open-alert-summary" className="market-open-alert__summary">
                        <span aria-hidden="true">
                            {summaryText.slice(0, typedLength)}
                            {typedLength < summaryText.length && (
                                <span className="market-open-alert__summary-cursor" />
                            )}
                        </span>
                        <span className="market-open-alert__sr-only">"{summaryText}"</span>
                    </p>

                    {data.issues.length > 0 && (
                        <div className="market-open-alert__issue-section">
                            <ul className="market-open-alert__issues" aria-label="주요 시장 이슈">
                                {data.issues.slice(0, 3).map((issue, index) => (
                                    <li key={issue.issueRank}>
                                        <button
                                            type="button"
                                            className={`market-open-alert__issue market-open-alert__issue--${index + 1}`}
                                            onClick={() => void openIssue(issue)}
                                            disabled={loadingIssueRank !== null}
                                            aria-label={issue.title}
                                        >
                                            <span className="market-open-alert__issue-content">
                                                <span className="market-open-alert__issue-title-text">
                                                    {issue.title}
                                                </span>
                                            </span>
                                        </button>
                                    </li>
                                ))}
                            </ul>
                        </div>
                    )}

                    {issueError && (
                        <p className="market-open-alert__error" role="alert">{issueError}</p>
                    )}

                    <div className="market-open-alert__actions">
                        <Link to="/news" className="market-open-alert__news-link" onClick={acknowledge}>
                            뉴스 전체 보기
                        </Link>
                        <button
                            ref={acknowledgeButtonRef}
                            type="button"
                            className="market-open-alert__acknowledge"
                            onClick={acknowledge}
                        >
                            읽었어요
                        </button>
                    </div>
                </section>
            </div>

            {selectedIssueId && (
                <NewsIssueDetailModal
                    issueId={selectedIssueId}
                    onClose={() => setSelectedIssueId(null)}
                />
            )}
        </>
    );
}
