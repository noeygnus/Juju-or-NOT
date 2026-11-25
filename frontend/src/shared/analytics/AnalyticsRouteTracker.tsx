import { useEffect } from "react";
import { useLocation } from "react-router";
import { trackPageView } from "../lib/analytics";

const PAGE_TITLES: Record<string, string> = {
    "/": "로그인",
    "/login": "로그인",
    "/signup/profile": "프로필 설정",
    "/main": "메인",
    "/mypage": "마이페이지",
    "/game": "게임",
    "/stock": "주식",
    "/stock/list": "종목 목록",
    "/portfolio": "내 자산",
    "/ranking": "랭킹",
    "/news": "뉴스",
};

function getPageTitle(pathname: string) {
    if (/^\/stock\/list\/[^/]+$/.test(pathname)) return "종목 상세";
    if (/^\/news\/[^/]+$/.test(pathname)) return "뉴스 상세";
    if (pathname.startsWith("/auth/")) return "소셜 로그인 처리";
    return PAGE_TITLES[pathname] ?? "주주 될래말래";
}

export function AnalyticsRouteTracker() {
    const { pathname } = useLocation();

    useEffect(() => {
        trackPageView(pathname, getPageTitle(pathname));
    }, [pathname]);

    return null;
}
