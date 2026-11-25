import { useEffect, useState } from "react";
import { trackEvent } from "../../../shared/lib/analytics";
import { getSessionBriefing, type NewsIssueSummary } from "../api/newsBriefing";
import { SearchInput } from "../../../shared/ui/SearchInput";
import "./NewsIssueList.css";

interface NewsIssueListProps {
    sessionNo: number;
    onSelectIssue: (issueId: string) => void;
}

/** 이미지가 아직 없거나 깨졌을 때 임시로 보여줄 주제별 아이콘. 제목/키워드에서 첫 매치를 사용한다. */
const TOPIC_ICONS: { pattern: RegExp; icon: string }[] = [
    { pattern: /반도체|칩|파운드리/, icon: "🖥️" },
    { pattern: /금리|연준|기준금리|fed/i, icon: "🏦" },
    { pattern: /환율|달러|엔화|위안/, icon: "💱" },
    { pattern: /부동산|아파트|주택/, icon: "🏠" },
    { pattern: /유가|원유|에너지|석유/, icon: "🛢️" },
    { pattern: /코스피|코스닥|증시|주가|주식/, icon: "📈" },
    { pattern: /수출|무역|관세|공급망/, icon: "🚢" },
    { pattern: /인공지능|ai|챗봇/i, icon: "🤖" },
    { pattern: /자동차|전기차|배터리/, icon: "🚗" },
    { pattern: /바이오|제약|신약/, icon: "💊" },
    { pattern: /실적|어닝|영업이익|매출/, icon: "💰" },
    { pattern: /암호화폐|비트코인|가상자산/, icon: "🪙" },
];
const DEFAULT_ISSUE_ICON = "📰";

function getIssueIcon(issue: NewsIssueSummary): string {
    const text = `${issue.title} ${issue.keywords.join(" ")}`;
    return TOPIC_ICONS.find(({ pattern }) => pattern.test(text))?.icon ?? DEFAULT_ISSUE_ICON;
}

/** 백엔드가 이슈 목록에 카테고리를 내려주지 않아(명세서 기준) 카테고리 탭은 없앴다. 검색은 이 세션 이슈 안에서만 클라이언트 필터링한다. */
export function NewsIssueList({ sessionNo, onSelectIssue }: NewsIssueListProps) {
    const [query, setQuery] = useState("");
    const [allIssues, setAllIssues] = useState<NewsIssueSummary[]>([]);
    const [brokenThumbnails, setBrokenThumbnails] = useState<Set<string>>(new Set());

    useEffect(() => {
        if (sessionNo <= 0) return;
        let cancelled = false;
        getSessionBriefing(sessionNo).then((next) => {
            if (!cancelled) setAllIssues(next);
        });
        return () => {
            cancelled = true;
        };
    }, [sessionNo]);

    const keyword = query.trim().toLowerCase();
    const sessionIssues = sessionNo <= 0 ? [] : allIssues;
    const issues = keyword
        ? sessionIssues.filter(
              (issue) =>
                  issue.title.toLowerCase().includes(keyword) ||
                  issue.keywords.some((k) => k.toLowerCase().includes(keyword)),
          )
        : sessionIssues;

    return (
        <section className="news-issue-list" aria-label="실시간 시장 브리핑">
            <div className="news-issue-list__header">
                <h2>실시간 시장 브리핑</h2>
                <p>AI가 선별한 주요 이슈로, 지금 시장을 한눈에</p>
            </div>

            <SearchInput
                className="news-issue-list__search-wrap"
                value={query}
                onChange={setQuery}
                placeholder="이슈를 검색하세요 (예: 반도체, 미국, 금리)"
                ariaLabel="이슈 검색"
            />

            {issues.length === 0 ? (
                query || sessionNo > 0 ? (
                    <p className="news-issue-list__empty">
                        {query ? `"${query}"에 해당하는 이슈가 없어요.` : "이 장에는 표시할 이슈가 없어요."}
                    </p>
                ) : (
                    <div className="news-issue-list__empty news-issue-list__empty--pre-open">
                        <img className="news-issue-list__empty-icon" src="/assets/news/open.svg" alt="" aria-hidden="true" />
                        <p>아직 오늘 장이 시작되지 않았어요. <br/> 09:00에 첫 브리핑이 열려요!</p>
                    </div>
                )
            ) : (
                <ul className="news-issue-list__items">
                    {issues.map((issue) => (
                        <li key={issue.issueId}>
                            <button
                                type="button"
                                className="news-issue-list__card"
                                onClick={() => {
                                    trackEvent("news_issue_click", {
                                        issue_id: issue.issueId,
                                        issue_rank: issue.issueRank,
                                    });
                                    onSelectIssue(issue.issueId);
                                }}
                            >
                                <span className="news-issue-list__thumbnail" aria-hidden="true">
                                    {issue.imageUrl && !brokenThumbnails.has(issue.issueId) ? (
                                        <img
                                            src={issue.imageUrl}
                                            alt=""
                                            onError={() =>
                                                setBrokenThumbnails((prev) => new Set(prev).add(issue.issueId))
                                            }
                                        />
                                    ) : (
                                        getIssueIcon(issue)
                                    )}
                                </span>
                                <span className="news-issue-list__body">
                                    <span className="news-issue-list__title-row">
                                        <span className="news-issue-list__rank">이슈 {issue.issueRank}</span>
                                        <span className="news-issue-list__title">{issue.title}</span>
                                    </span>
                                    <span className="news-issue-list__keywords">
                                        {issue.keywords.map((kw) => (
                                            <span key={kw} className="news-issue-list__keyword">#{kw}</span>
                                        ))}
                                    </span>
                                </span>
                            </button>
                        </li>
                    ))}
                </ul>
            )}
        </section>
    );
}
