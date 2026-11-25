import { useEffect, useState } from "react";
import { getCurrentSessionInfo, type GameSessionInfo } from "../api/gameSession";
import "./NewsSessionBar.css";

export function NewsSessionBar() {
    const [info, setInfo] = useState<GameSessionInfo | null>(null);

    useEffect(() => {
        let cancelled = false;
        getCurrentSessionInfo().then((next) => {
            if (!cancelled) setInfo(next);
        });
        return () => {
            cancelled = true;
        };
    }, []);

    if (!info) return null;

    return (
        <section className="news-session-bar" aria-label="게임 장 현황">
            <div className="news-session-bar__date">
                <p className="news-session-bar__date-label">
                    {info.gameDateLabel}
                    <span className={`news-session-bar__status${info.isMarketOpen ? " is-open" : ""}`}>
                        {info.isMarketOpen ? "장중" : "장마감"}
                    </span>
                </p>
                <p className="news-session-bar__hint">
                    {info.isMarketOpen ? "오늘도 활기찬 시장이 열렸어요. 좋은 기회를 찾아보세요!" : "오늘 장이 마감됐어요."}
                </p>
            </div>

            <div className="news-session-bar__session">
                <p className="news-session-bar__session-label">
                    36개 장 중 현재 {info.sessionNo}번째 장
                    <span className="news-session-bar__info" title="게임 속 하루는 9시간(09:00~18:00)! 15분마다 한 장씩, 총 36개 장으로 나뉘어요.">
                        ?
                    </span>
                </p>
                <div className="news-session-bar__timeline">
                    <span>개장 {info.openLabel}</span>
                    <span>지금 {info.nowLabel}</span>
                    <span>마감 {info.closeLabel}</span>
                </div>
            </div>
        </section>
    );
}
