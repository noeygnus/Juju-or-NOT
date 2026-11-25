import { useEffect } from "react";
import { useLocation } from "react-router";

const THEME_STORAGE_KEY = "homeTheme";

/**
 * 홈 화면의 라이트/다크 토글 상태(localStorage)를 <html data-theme>에 반영한다.
 * 토글 버튼은 홈에만 있고, localStorage의 `storage` 이벤트는 같은 탭에서 쓴 값 변경엔
 * 안 울리므로, 라우트가 바뀔 때마다(=홈에서 다른 화면으로 넘어올 때) 다시 읽어 동기화한다.
 */
export function ThemeSync() {
    const { pathname } = useLocation();

    useEffect(() => {
        const theme = localStorage.getItem(THEME_STORAGE_KEY) === "dark" ? "dark" : "light";
        document.documentElement.dataset.theme = theme;
    }, [pathname]);

    return null;
}
