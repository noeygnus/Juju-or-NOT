import { useEffect, useState } from "react";
import {
    getAllInvestmentRankings,
    sortBoard,
    subscribeRealtimeRanking,
    type RankingBoardItem,
    type RankingItem,
} from "../api/investmentRanking";
import { fallbackUpdatedAtIso, formatRankingTime } from "../utils/formatRankingTime";
import { scheduleHourlyRefresh } from "../utils/scheduleHourlyRefresh";
import "./RankingTable.css";

const MEDAL_IMAGES: Record<number, string> = {
    1: "/assets/ranking/gold.png",
    2: "/assets/ranking/silver.png",
    3: "/assets/ranking/bronze.png",
};
const CHARACTER_AVATARS: Record<number, string> = {
    0: "/assets/profile/h_.png",
    1: "/assets/profile/l_.png",
    2: "/assets/profile/t_.png",
};
const PAGE_SIZE = 7;
const PAGE_WINDOW_SIZE = 5;

/** 현재 페이지를 중심으로 페이지 번호 버튼을 최대 windowSize개만 보여준다. */
function getPageWindow(current: number, total: number, windowSize: number): number[] {
    if (total <= windowSize) return Array.from({ length: total }, (_, i) => i + 1);
    const start = Math.max(1, Math.min(current - Math.floor(windowSize / 2), total - windowSize + 1));
    return Array.from({ length: windowSize }, (_, i) => start + i);
}

function RankingRow({
    item,
    displayRank,
    isMe,
}: {
    item: RankingItem;
    displayRank: number;
    isMe: boolean;
}) {
    const profitAmountClass =
        item.profitAmount > 0 ? "is-up" : item.profitAmount < 0 ? "is-down" : "is-neutral";

    return (
        <tr className={isMe ? "is-me" : ""}>
            <td className="ranking-table__rank">
                <span className="ranking-table__rank-value">
                    {MEDAL_IMAGES[displayRank] ? (
                        <img className="ranking-table__medal" src={MEDAL_IMAGES[displayRank]} alt={`${displayRank}위`} />
                    ) : (
                        displayRank
                    )}
                </span>
            </td>
            <td>
                <span className="ranking-table__nickname">
                    <span className="ranking-table__avatar" aria-hidden="true">
                        {item.characterId !== null && CHARACTER_AVATARS[item.characterId] ? (
                            <img src={CHARACTER_AVATARS[item.characterId]} alt="" />
                        ) : (
                            item.nickname.charAt(0)
                        )}
                    </span>
                    <span className="ranking-table__nickname-text">{item.nickname}</span>
                </span>
            </td>
            <td className={profitAmountClass}>
                {item.profitAmount > 0 ? "+" : ""}
                {item.profitAmount.toLocaleString()}원
            </td>
        </tr>
    );
}

/** 내 순위가 현재 페이지에 없을 때 테이블 아래에 별도 카드로 보여준다. */
function MyRankingCard({ item, rank }: { item: RankingItem; rank: number }) {
    const profitAmountClass =
        item.profitAmount > 0 ? "is-up" : item.profitAmount < 0 ? "is-down" : "is-neutral";

    return (
        <div className="ranking-table__my-rank" aria-label="내 순위">
            <span className="ranking-table__my-rank-rank">{rank}</span>
            <span className="ranking-table__my-rank-nickname">
                <span className="ranking-table__avatar" aria-hidden="true">
                    {item.characterId !== null && CHARACTER_AVATARS[item.characterId] ? (
                        <img src={CHARACTER_AVATARS[item.characterId]} alt="" />
                    ) : (
                        item.nickname.charAt(0)
                    )}
                </span>
                {item.nickname} (나)
            </span>
            <span className={`ranking-table__my-rank-amount ${profitAmountClass}`}>
                {item.profitAmount > 0 ? "+" : ""}
                {item.profitAmount.toLocaleString()}원
            </span>
        </div>
    );
}

export function RankingTable() {
    const [page, setPage] = useState(1);
    const [restItems, setRestItems] = useState<RankingItem[]>([]);
    const [restMyRanking, setRestMyRanking] = useState<RankingItem | null>(null);
    const [board, setBoard] = useState<RankingBoardItem[] | null>(null);
    const [boardAsOf, setBoardAsOf] = useState<string | null>(null);
    // 실시간 보드에서 "내 순위"를 다시 찾을 때 쓸 닉네임. REST 응답으로 한 번 확보해두면
    // 이후 보드가 갱신돼도(장중 1분 주기) 이 값으로 계속 내 항목을 추적할 수 있다.
    const [myNickname, setMyNickname] = useState<string | null>(null);

    useEffect(() => {
        let cancelled = false;
        const loadRankings = () => {
            getAllInvestmentRankings("amount").then((result) => {
                if (cancelled) return;
                setRestItems(result.items);
                setRestMyRanking(result.myRanking);
                if (result.myRanking) setMyNickname(result.myRanking.nickname);
            });
        };

        const cancelRefresh = scheduleHourlyRefresh(loadRankings);
        return () => {
            cancelled = true;
            cancelRefresh();
        };
    }, []);

    // 실시간 보드는 한 번만 구독하고 수익 금액 기준으로 정렬한다.
    // 장중에만 push되고 폐장 중엔 안 오므로 REST 데이터로 대체한다.
    useEffect(() => {
        return subscribeRealtimeRanking((newBoard, asOf) => {
            setBoard(newBoard);
            setBoardAsOf(asOf);
        });
    }, []);

    const items = board ? sortBoard(board, "amount") : restItems;
    const myRanking = board
        ? (myNickname ? (items.find((item) => item.nickname === myNickname) ?? null) : restMyRanking)
        : restMyRanking;
    // WS가 아직 한 번도 안 왔을 때는 REST에 갱신 시각 필드가 없어서(백엔드 미지원) 임시 시각을
    // 보여주고, WS 응답이 한 번이라도 오면 그때부터는 그 값(boardAsOf)으로 완전히 대체한다.
    // 장 시작 전(자정~09:00)에는 "지금"이 아니라 전날 마감(18:00) 기준 값이 최신이므로 그걸 보여준다.
    const updatedAt = boardAsOf ?? fallbackUpdatedAtIso();

    const totalPages = Math.max(1, Math.ceil(items.length / PAGE_SIZE));
    const currentPage = Math.min(page, totalPages);
    const pageStart = (currentPage - 1) * PAGE_SIZE;
    const pageEnd = currentPage * PAGE_SIZE;
    const pageItems = items.slice(pageStart, pageEnd);

    // 백엔드가 매긴 rank는 탈퇴 유저가 빠지면 갱신 전까지 번호가 비어 보일 수 있어 쓰지 않고,
    // 목록 안에서의 위치(1,2,3...)를 그대로 순위로 표기한다.
    const myIndex = myRanking ? items.findIndex((item) => item.nickname === myRanking.nickname) : -1;

    const visibleEntries = pageItems.map((item, index) => ({
        item,
        displayRank: pageStart + index + 1,
        isMe: myRanking?.nickname === item.nickname,
    }));

    // 페이지가 7개(PAGE_SIZE)로 꽉 차고 내 순위 카드까지 같이 뜰 때만 오른쪽 컬럼 높이만큼 채운다.
    const isFullPage = pageItems.length === PAGE_SIZE && Boolean(myRanking);

    return (
        <section className="ranking-table" aria-label="투자 랭킹 목록">
            <div className="ranking-table__heading">
                <div className="ranking-table__title-row">
                    <h2 className="ranking-table__title">랭킹 리스트</h2>
                    <span className="ranking-table__info" tabIndex={0}>
                        <span className="ranking-table__info-icon" aria-hidden="true">
                            !
                        </span>
                        <span className="ranking-table__tooltip" role="tooltip">
                            장 진행 중 1분 주기로 갱신됩니다.
                        </span>
                    </span>
                </div>
                {updatedAt && (
                    <time className="ranking-table__updated-at" dateTime={updatedAt}>
                        {formatRankingTime(updatedAt)} 기준
                    </time>
                )}
            </div>
            {visibleEntries.length === 0 ? (
                <p className="ranking-table__empty">랭킹 데이터가 없어요.</p>
            ) : (
                <table className={`ranking-table__table--balanced${isFullPage ? " ranking-table__table--full" : ""}`}>
                    <colgroup>
                        <col className="ranking-table__col-rank" />
                        <col className="ranking-table__col-nickname" />
                        <col className="ranking-table__col-metric" />
                    </colgroup>
                    <thead>
                        <tr>
                            <th className="ranking-table__rank">순위</th>
                            <th>닉네임</th>
                            <th>수익 금액</th>
                        </tr>
                    </thead>
                    <tbody>
                        {visibleEntries.map(({ item, displayRank, isMe }) => (
                            <RankingRow
                                key={item.nickname}
                                item={item}
                                displayRank={displayRank}
                                isMe={isMe}
                            />
                        ))}
                    </tbody>
                </table>
            )}

            {myRanking && <MyRankingCard item={myRanking} rank={myIndex + 1} />}

            {totalPages > 1 && (
                <div className="ranking-table__pagination" aria-label="페이지 이동">
                    <button
                        type="button"
                        className="ranking-table__page-arrow"
                        disabled={currentPage === 1}
                        onClick={() => setPage(1)}
                        aria-label="첫 페이지"
                    >
                        &#8810;
                    </button>
                    <button
                        type="button"
                        className="ranking-table__page-arrow"
                        disabled={currentPage === 1}
                        onClick={() => setPage(currentPage - 1)}
                        aria-label="이전 페이지"
                    >
                        &lt;
                    </button>
                    {getPageWindow(currentPage, totalPages, PAGE_WINDOW_SIZE).map((pageNumber) => (
                        <button
                            key={pageNumber}
                            type="button"
                            className={`ranking-table__page-number${pageNumber === currentPage ? " is-active" : ""}`}
                            onClick={() => setPage(pageNumber)}
                        >
                            {pageNumber}
                        </button>
                    ))}
                    <button
                        type="button"
                        className="ranking-table__page-arrow"
                        disabled={currentPage === totalPages}
                        onClick={() => setPage(currentPage + 1)}
                        aria-label="다음 페이지"
                    >
                        &gt;
                    </button>
                    <button
                        type="button"
                        className="ranking-table__page-arrow"
                        disabled={currentPage === totalPages}
                        onClick={() => setPage(totalPages)}
                        aria-label="마지막 페이지"
                    >
                        &#8811;
                    </button>
                </div>
            )}
        </section>
    );
}
