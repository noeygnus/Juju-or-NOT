import { useState } from "react";
import { searchRanking, type RankingItem } from "../api/investmentRanking";
import { SearchInput } from "../../../shared/ui/SearchInput";
import { formatProfitRate } from "../utils/formatProfitRate";
import "./RankingSearch.css";

type SearchState = "idle" | "found" | "not-found";

const CHARACTER_AVATARS: Record<number, string> = {
    0: "/assets/profile/h_.png",
    1: "/assets/profile/l_.png",
    2: "/assets/profile/t_.png",
};

export function RankingSearch() {
    const [query, setQuery] = useState("");
    const [result, setResult] = useState<RankingItem | null>(null);
    const [state, setState] = useState<SearchState>("idle");
    const profitAmountClass = result
        ? result.profitAmount > 0
            ? "is-up"
            : result.profitAmount < 0
                ? "is-down"
                : "is-neutral"
        : "is-neutral";
    const profitRate = result ? formatProfitRate(result.profitRate) : null;

    const handleSearch = async () => {
        const trimmed = query.trim();
        if (!trimmed) return;
        const item = await searchRanking("amount", trimmed);
        if (item) {
            setResult(item);
            setState("found");
        } else {
            setResult(null);
            setState("not-found");
        }
    };

    return (
        <section className="ranking-search" aria-label="유저 검색">
            <h2>유저 검색</h2>

            <div className="ranking-search__row">
                <SearchInput
                    className="ranking-search__input-wrap"
                    value={query}
                    onChange={setQuery}
                    onKeyDown={(event) => {
                        if (event.key === "Enter") handleSearch();
                    }}
                    placeholder="닉네임을 입력하세요 (Enter로 검색)"
                    ariaLabel="닉네임 검색"
                />
                <button type="button" className="ranking-search__button" onClick={handleSearch}>
                    검색
                </button>
            </div>

            {state === "not-found" && (
                <p className="ranking-search__empty">"{query}" 닉네임을 찾을 수 없어요.</p>
            )}

            {state === "found" && result && (
                <div className="ranking-search__result">
                    <span className="ranking-search__avatar" aria-hidden="true">
                        {result.characterId !== null && CHARACTER_AVATARS[result.characterId] ? (
                            <img src={CHARACTER_AVATARS[result.characterId]} alt="" />
                        ) : (
                            result.nickname.charAt(0)
                        )}
                    </span>
                    <div className="ranking-search__result-nickname">
                        <span className="ranking-search__rank">{result.rank}위</span>
                        <strong>{result.nickname}</strong>
                    </div>
                    <div className="ranking-search__stats">
                        <div>
                            <p className="ranking-search__stat-label">수익 금액</p>
                            <p className={`ranking-search__stat-value ${profitAmountClass}`}>
                                {result.profitAmount > 0 ? "+" : ""}
                                {result.profitAmount.toLocaleString()}원
                            </p>
                        </div>
                        <div>
                            <p className="ranking-search__stat-label">수익률</p>
                            <p className={`ranking-search__stat-value ${profitRate?.className}`}>
                                {profitRate?.text}
                            </p>
                        </div>
                    </div>
                </div>
            )}
        </section>
    );
}
