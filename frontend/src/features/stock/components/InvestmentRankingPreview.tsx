import { useEffect, useState } from "react";
import { Link } from "react-router";
import {
    getInvestmentRanking,
    sortBoard,
    subscribeRealtimeRanking,
    type RankingBoardItem,
    type RankingItem,
} from "../../ranking/api/investmentRanking";
import { fallbackUpdatedAtIso, formatRankingTime } from "../../ranking/utils/formatRankingTime";
import { scheduleHourlyRefresh } from "../../ranking/utils/scheduleHourlyRefresh";
import "./InvestmentRankingPreview.css";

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

const PREVIEW_COUNT = 5;
// 0원(미거래 추정) 유저가 필터링되면 앞쪽 5명이 안 채워질 수 있어 넉넉히 받아온 뒤 클라이언트에서 5개만 자른다.
const PREVIEW_FETCH_SIZE = 20;

export function InvestmentRankingPreview() {
    const [restItems, setRestItems] = useState<RankingItem[]>([]);
    const [board, setBoard] = useState<RankingBoardItem[] | null>(null);
    const [boardAsOf, setBoardAsOf] = useState<string | null>(null);

    useEffect(() => {
        let cancelled = false;
        const loadRankings = () => {
            getInvestmentRanking("amount", 0, PREVIEW_FETCH_SIZE).then((result) => {
                if (cancelled) return;
                setRestItems(result.items);
            });
        };

        const cancelRefresh = scheduleHourlyRefresh(loadRankings);
        return () => {
            cancelled = true;
            cancelRefresh();
        };
    }, []);

    // 실시간 보드는 한 번만 구독하고 수익 금액 기준으로 정렬한다.
    useEffect(() => {
        return subscribeRealtimeRanking((newBoard, asOf) => {
            setBoard(newBoard);
            setBoardAsOf(asOf);
        });
    }, []);

    const items = (board ? sortBoard(board, "amount") : restItems).slice(0, PREVIEW_COUNT);
    // WS가 아직 한 번도 안 왔을 때는 임시 시각을 보여주고, WS 응답이 오면 그때부터 그 값으로 대체한다.
    // 장 시작 전(자정~09:00)에는 전날 마감(18:00) 기준 값을 보여준다.
    const updatedAt = boardAsOf ?? fallbackUpdatedAtIso();

    return (
        <section className="investment-ranking-preview" aria-label="투자 랭킹">
            <div className="investment-ranking-preview__header">
                <div className="investment-ranking-preview__heading">
                    <div className="investment-ranking-preview__title-row">
                        <h2>투자 랭킹 Top5</h2>
                        <span className="investment-ranking-preview__info" tabIndex={0}>
                            <span className="investment-ranking-preview__info-icon" aria-hidden="true">
                                !
                            </span>
                            <span className="investment-ranking-preview__tooltip" role="tooltip">
                                장 진행중 1분 주기로 갱신됩니다.
                            </span>
                        </span>
                    </div>
                    {updatedAt && (
                        <time className="investment-ranking-preview__updated-at" dateTime={updatedAt}>
                            {formatRankingTime(updatedAt)} 기준
                        </time>
                    )}
                </div>
                <Link className="investment-ranking-preview__more" to="/ranking">더보기 &gt;</Link>
            </div>

            <table className="investment-ranking-preview__table">
                <colgroup>
                    <col className="investment-ranking-preview__col-rank" />
                    <col className="investment-ranking-preview__col-nickname" />
                    <col className="investment-ranking-preview__col-metric" />
                </colgroup>
                <thead>
                    <tr>
                        <th className="investment-ranking-preview__rank">순위</th>
                        <th>닉네임</th>
                        <th>수익 금액</th>
                    </tr>
                </thead>
                <tbody>
                    {items.map((item, index) => {
                        const profitAmountClass =
                            item.profitAmount > 0 ? "is-up" : item.profitAmount < 0 ? "is-down" : "is-neutral";
                        // 백엔드 rank는 탈퇴 유저가 빠지면 갱신 전까지 번호가 비어 보일 수 있어 쓰지 않고,
                        // 목록 안에서의 위치(1,2,3...)를 그대로 순위로 표기한다.
                        const displayRank = index + 1;

                        return (
                            <tr key={item.nickname}>
                                <td className="investment-ranking-preview__rank">
                                    <span className="investment-ranking-preview__rank-value">
                                        {MEDAL_IMAGES[displayRank] ? (
                                            <img className="investment-ranking-preview__medal" src={MEDAL_IMAGES[displayRank]} alt={`${displayRank}위`} />
                                        ) : (
                                            displayRank
                                        )}
                                    </span>
                                </td>
                                <td>
                                    <span className="investment-ranking-preview__nickname">
                                        <span className="investment-ranking-preview__avatar" aria-hidden="true">
                                            {item.characterId !== null && CHARACTER_AVATARS[item.characterId] && (
                                                <img src={CHARACTER_AVATARS[item.characterId]} alt="" />
                                            )}
                                        </span>
                                        <span className="investment-ranking-preview__nickname-text">{item.nickname}</span>
                                    </span>
                                </td>
                                <td className={profitAmountClass}>
                                    {item.profitAmount > 0 ? "+" : ""}
                                    {item.profitAmount.toLocaleString()}원
                                </td>
                            </tr>
                        );
                    })}
                </tbody>
            </table>
        </section>
    );
}
