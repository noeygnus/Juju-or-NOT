import { Link, NavLink } from "react-router";
import { useAssetSummary } from "../../features/stock/hooks/useAssetSummary";
import { ProfileMenu } from "./ProfileMenu";

export function Header() {
    const { summary } = useAssetSummary();
    const balance = summary ? `${summary.availableCash.toLocaleString()}P` : undefined;

    return (
        <>
            <a className="skip-link" href="#main-content">본문으로 이동</a>
            <header className="header">
                <Link className="brand" to="/main">
                    <img src="/assets/logo.png" alt="주주 될래말래" />
                    <span className="brand__tagline">
                        배우고 투자하며,
                        <br />
                        더 멀리
                    </span>
                </Link>
                <nav aria-label="주요 메뉴">
                    <NavLink to="/game"><img className="nav-icon nav-icon--game" src="/assets/header/game.png" alt="" aria-hidden="true" /> 게임</NavLink>
                    <NavLink to="/stock" end><img className="nav-icon" src="/assets/header/stock.png" alt="" aria-hidden="true" /> 홈</NavLink>
                    <NavLink to="/stock/list"><img className="nav-icon" src="/assets/header/domestic.png" alt="" aria-hidden="true" /> 종목</NavLink>
                    <NavLink to="/news"><img className="nav-icon" src="/assets/header/news.png" alt="" aria-hidden="true" /> 뉴스</NavLink>
                    <NavLink to="/portfolio"><img className="nav-icon" src="/assets/header/assets.png" alt="" aria-hidden="true" /> 자산</NavLink>
                    <NavLink to="/ranking"><img className="nav-icon" src="/assets/header/ranking.png" alt="" aria-hidden="true" /> 랭킹</NavLink>
                </nav>
                <div className="header-actions">
                    <ProfileMenu balance={balance} />
                </div>
            </header>
        </>
    );
}
