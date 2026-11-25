import { useMarketStatus } from "../hooks/useMarketStatus";
import { formatClock, formatCountdown, pad } from "../utils/formatTime";
import "./MarketStatusBar.css";

export function MarketStatusBar() {
    const { status, displayNowMs } = useMarketStatus();

    if (!status || displayNowMs === null) return null;

    const isPreOpenPreview = import.meta.env.DEV
        && new URLSearchParams(window.location.search).get("marketPreview") === "preopen";
    const effectiveNowMs = isPreOpenPreview
        ? status.openMs - 30 * 60 * 1000
        : displayNowMs;
    const isMarketOpen = !isPreOpenPreview && status.isOpen;

    const total = status.closeMs - status.openMs;
    const elapsed = effectiveNowMs - status.openMs;
    const progressPercent = Math.min(100, Math.max(0, (elapsed / total) * 100));
    const remainingMs = status.closeMs - effectiveNowMs;

    const ONE_HOUR_MS = 60 * 60 * 1000;
    const nextOpenMs = effectiveNowMs < status.openMs ? status.openMs : status.openMs + 24 * ONE_HOUR_MS;
    const msUntilOpen = nextOpenMs - effectiveNowMs;
    const isPreOpenSoon = !isMarketOpen && msUntilOpen <= ONE_HOUR_MS;
    const minutesUntilOpen = Math.max(0, Math.ceil(msUntilOpen / (60 * 1000)));

    const openHour = new Date(status.openMs).getHours();
    const closeHour = new Date(status.closeMs).getHours();
    const hourTicks = Array.from({ length: closeHour - openHour + 1 }, (_, index) => {
        const hour = openHour + index;
        const tickMs = status.openMs + (hour - openHour) * 60 * 60 * 1000;
        const percent = ((tickMs - status.openMs) / total) * 100;
        return { hour, percent };
    });

    return (
        <section className="market-status-bar" aria-label="시장 상태">
            <div className="market-status-bar__col market-status-bar__col--date">
                <div className="market-status-bar__date-row">
                    <img className="market-status-bar__date-icon" src="/assets/stock/stock_calendar.png" alt="" aria-hidden="true" />
                    <span className="market-status-bar__date">{status.tradeDateLabel}</span>
                </div>
                {(isMarketOpen || isPreOpenSoon) && (
                    <div className="market-status-bar__countdown-wrap">
                    <p className="market-status-bar__countdown-label">
                        {isMarketOpen ? "장 마감까지" : "장 시작까지"}
                    </p>
                {isMarketOpen && (
                    <p className="market-status-bar__countdown">{formatCountdown(remainingMs)}</p>
                )}
                {!isMarketOpen && isPreOpenSoon && (
                    <p className="market-status-bar__countdown">{minutesUntilOpen}분</p>
                )}
                    </div>
                )}
            </div>

            <div className="market-status-bar__col market-status-bar__col--progress">
                <div className="market-status-bar__track-row">
                    <div className="market-status-bar__endpoint">
                        <span className="market-status-bar__endpoint-label">장 시작</span>
                    </div>

                    <div className="market-status-bar__track">
                        <div className="market-status-bar__fill" style={{ width: `${progressPercent}%` }} />
                        {hourTicks.map(({ hour, percent }) => (
                            <span
                                key={hour}
                                className={`market-status-bar__tick${percent <= progressPercent ? " is-past" : ""}`}
                                style={{ left: `${percent}%` }}
                            >
                                {pad(hour)}:00
                            </span>
                        ))}
                        <div className="market-status-bar__thumb-wrap" style={{ left: `${progressPercent}%` }}>
                            <span className="market-status-bar__current-time">현재 {formatClock(effectiveNowMs)}</span>
                            <img className="market-status-bar__plane" src="/assets/header/game.png" alt="" aria-hidden="true" />
                        </div>
                    </div>

                    <div className="market-status-bar__endpoint market-status-bar__endpoint--close">
                        <span className="market-status-bar__endpoint-label">장 마감</span>
                    </div>
                </div>
            </div>
        </section>
    );
}
