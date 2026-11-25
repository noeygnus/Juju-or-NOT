import { apiGet, ApiError } from "../../stock/api/httpClient";

export type IssueCategory = "MARKET" | "COMPANY";

export interface NewsIssueSummary {
    issueId: string;
    issueRank: number;
    title: string;
    imageUrl: string;
    keywords: string[];
}

interface NewsIssueListResponseDto {
    sessionNo: number;
    currentSessionNo: number;
    gameDayNo: number;
    gameDate: string | null;
    issues: NewsIssueSummary[];
}

/**
 * 특정 장(세션)의 이슈 목록을 조회한다. `sessionNo` 생략 시 현재 라이브 세션 기준.
 * 백엔드가 카테고리/키워드 서버 필터를 지원하지 않아(노션 명세서 본문 기준), 검색은 프론트에서
 * 이 세션의 이슈 목록 내에서만 클라이언트 필터링한다.
 */
export async function getSessionBriefing(sessionNo?: number): Promise<NewsIssueSummary[]> {
    const data = await apiGet<NewsIssueListResponseDto>("/api/v1/news/issues", { sessionNo });
    return data.issues;
}

export interface NewsArticleRef {
    articleRank: number;
    displayTitle: string;
    originalTitle?: string;
    original_title?: string;
    publisher: string;
    publishedDate: string;
    originalUrl: string;
}

export interface NewsIssueSection {
    sectionOrder: number;
    title: string;
    content: string;
}

export interface NewsIssueDetail {
    issueId: string;
    gameDayNo: number;
    gameDate: string;
    issueRank: number;
    category: IssueCategory;
    title: string;
    imageUrl: string;
    summaryPoints: string[];
    sections: NewsIssueSection[];
    keywords: string[];
    articles: NewsArticleRef[];
}

interface NewsIssueDetailResponseDto {
    issueId: string;
    gameDayNo: number;
    gameDate: string;
    issueRank: number;
    category: string;
    title: string;
    imageUrl: string;
    summaryPoints: string[];
    sections: NewsIssueSection[];
    keywords: string[];
    articles: NewsArticleRef[];
}

/** `GET /api/v1/news/issues/{issueId}` — 이슈를 찾을 수 없으면(404) null을 반환한다. */
export async function getIssueDetail(issueId: string): Promise<NewsIssueDetail | null> {
    if (!issueId) return null;
    try {
        const data = await apiGet<NewsIssueDetailResponseDto>(`/api/v1/news/issues/${issueId}`);
        return { ...data, category: data.category as IssueCategory };
    } catch (err) {
        if (err instanceof ApiError && err.status === 404) return null;
        throw err;
    }
}
