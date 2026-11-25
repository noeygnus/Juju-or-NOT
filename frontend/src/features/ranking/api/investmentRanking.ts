import { apiGet } from "../../stock/api/httpClient";
import { subscribeTopic } from "../../stock/api/socketClient";

export type RankingSort = "amount" | "rate";

export interface RankingItem {
    rank: number;
    characterId: number | null;
    nickname: string;
    profitAmount: number;
    profitRate: number;
}

/** 실시간 보드 한 행. 손익/수익률 두 순위를 동시에 갖고 있어, 탭(sort) 전환 시 재조회 없이 로컬에서 재정렬할 수 있다. */
export interface RankingBoardItem {
    characterId: number | null;
    nickname: string;
    profitAmount: number;
    profitRate: number;
    profitRank: number;
    returnRateRank: number;
}

export interface RankingListResult {
    items: RankingItem[];
    myRanking: RankingItem | null;
    page: number;
    totalPages: number;
    totalElements: number;
    updatedAt: string;
}

interface RankingItemDto {
    rank: number;
    characterId: number | null;
    nickname: string;
    profit: number;
    returnRate: number;
}

interface RankingListResponseDto {
    rankings: RankingItemDto[];
    myRanking: RankingItemDto | null;
    page: number;
    size: number;
    totalPages: number;
    totalElements: number;
    updatedAt: string;
}

const RANKING_FETCH_SIZE = 100;

const RANKING_TYPE: Record<RankingSort, string> = {
    amount: "PROFIT",
    rate: "RETURN_RATE",
};

function toRankingItem(dto: RankingItemDto): RankingItem {
    return {
        rank: dto.rank,
        characterId: dto.characterId,
        nickname: dto.nickname,
        profitAmount: dto.profit,
        profitRate: dto.returnRate,
    };
}

// 손익 0원 = 사실상 미거래 유저로 간주해 랭킹에서 숨긴다(요청 확인 완료, 거래횟수 필드 없이 근사치로 처리).
function hasTraded(item: RankingItem): boolean {
    return item.profitAmount !== 0;
}

async function fetchRankings(sort: RankingSort, page: number, size: number, nickname?: string) {
    const data = await apiGet<RankingListResponseDto>("/api/v1/rankings", {
        type: RANKING_TYPE[sort],
        nickname,
        page,
        size,
    });
    const myRanking = data.myRanking ? toRankingItem(data.myRanking) : null;
    return {
        items: data.rankings.map(toRankingItem).filter(hasTraded),
        myRanking: myRanking && hasTraded(myRanking) ? myRanking : null,
        page: data.page,
        totalPages: data.totalPages,
        totalElements: data.totalElements,
        updatedAt: data.updatedAt,
    };
}

/** 랭킹 목록 한 페이지(0-base) + 로그인 사용자의 순위(myRanking, 이 페이지에 없어도 항상 옴)를 조회한다. */
export async function getInvestmentRanking(sort: RankingSort, page = 0, size = 7): Promise<RankingListResult> {
    return fetchRankings(sort, page, size);
}

/** 서버 페이지를 모두 조회해 전체 랭킹을 하나의 목록으로 합친다. */
export async function getAllInvestmentRankings(sort: RankingSort): Promise<RankingListResult> {
    const first = await fetchRankings(sort, 0, RANKING_FETCH_SIZE);
    if (first.totalPages <= 1) return first;

    const remaining = await Promise.all(
        Array.from({ length: first.totalPages - 1 }, (_, index) =>
            fetchRankings(sort, index + 1, RANKING_FETCH_SIZE),
        ),
    );

    return {
        ...first,
        items: [first, ...remaining].flatMap((result) => result.items),
    };
}

/** 닉네임으로 랭킹을 검색한다. 정확히 일치하는 첫 결과만 사용하고, 없으면 null. */
export async function searchRanking(sort: RankingSort, nickname: string): Promise<RankingItem | null> {
    const trimmed = nickname.trim();
    if (!trimmed) return null;
    const { items } = await fetchRankings(sort, 0, 1, trimmed);
    return items[0] ?? null;
}

const RANKING_REALTIME_TOPIC = "/topic/rankings/return-rate";

interface RankingRealtimeItemDto {
    characterId: number | null;
    nickname: string;
    profit: number;
    returnRate: number;
    profitRank: number;
    returnRateRank: number;
}

interface RankingRealtimeMessageDto {
    asOf: string;
    rankings: RankingRealtimeItemDto[];
}

function toBoardItem(dto: RankingRealtimeItemDto): RankingBoardItem {
    return {
        characterId: dto.characterId,
        nickname: dto.nickname,
        profitAmount: dto.profit,
        profitRate: dto.returnRate,
        profitRank: dto.profitRank,
        returnRateRank: dto.returnRateRank,
    };
}

/**
 * 장중에만 1분 주기로 push되는 실시간 랭킹 보드(`/topic/rankings/return-rate`)를 구독한다.
 * 손익·수익률 순위를 동시에 담아오므로, 탭(sort) 전환은 재구독/재조회 없이 `sortBoard`로 로컬 재정렬만 하면 된다.
 * 폐장 중에는 아예 발행되지 않으니, 최초 데이터/오프장 표시는 REST(`getInvestmentRanking` 등)로 따로 채워야 한다.
 */
export function subscribeRealtimeRanking(onUpdate: (board: RankingBoardItem[], asOf: string) => void): () => void {
    return subscribeTopic<RankingRealtimeMessageDto>(RANKING_REALTIME_TOPIC, (message) => {
        const board = message.rankings.map(toBoardItem).filter((item) => item.profitAmount !== 0);
        onUpdate(board, message.asOf);
    });
}

/** 실시간 보드를 sort 기준 순위로 정렬해 기존 RankingItem[] 모양으로 변환한다. */
export function sortBoard(board: RankingBoardItem[], sort: RankingSort): RankingItem[] {
    const rankKey = sort === "amount" ? "profitRank" : "returnRateRank";
    return board
        .slice()
        .sort((a, b) => a[rankKey] - b[rankKey])
        .map((item) => ({
            rank: item[rankKey],
            characterId: item.characterId,
            nickname: item.nickname,
            profitAmount: item.profitAmount,
            profitRate: item.profitRate,
        }));
}
