import { useMarketStatus } from "../hooks/useMarketStatus";
import { formatCountdown } from "../utils/formatTime";
import "./MarketStatusMini.css";

export function MarketStatusMini() {
    const { status, displayNowMs } = useMarketStatus();

    if (!status || displayNowMs === null) return null;

    const remainingMs = status.closeMs - displayNowMs;

    return (
        <div className="market-status-mini">
            <p className="market-status-mini__label">현재 시장</p>
            <div className="market-status-mini__date-row">
                <span className="market-status-mini__date">{status.tradeDateLabel}</span>
                <span className={`market-status-mini__badge${status.isOpen ? " is-open" : ""}`}>
                    {status.isOpen ? "장중" : "장마감"}
                </span>
            </div>
            {status.isOpen && (
                <>
                    <p className="market-status-mini__countdown-label">다음 장 마감까지</p>
                    <p className="market-status-mini__countdown">{formatCountdown(remainingMs)}</p>
                </>
            )}
        </div>
    );
}
