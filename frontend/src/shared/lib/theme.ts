/**
 * lightweight-charts는 색상을 JS 옵션으로 직접 받아서 CSS 변수를 자동으로 못 따라간다.
 * 대신 `<html data-theme>`가 이미 반영해둔 CSS 변수의 실제 값을 읽어와서 넘긴다 — 라이트/다크
 * 값을 차트마다 따로 들고 있을 필요 없이 `app/styles.css`의 색상 토큰을 그대로 재사용한다(단일 소스).
 * 차트는 생성 시점에 한 번만 읽으면 충분하다 — 다크모드 토글이 홈 화면에만 있어서, 차트를 보는
 * 도중 테마가 바뀌는 경우가 없다(`ThemeSync` 참고).
 */
export function readThemeColor(variableName: string, fallback: string): string {
    const value = getComputedStyle(document.documentElement).getPropertyValue(variableName).trim();
    return value || fallback;
}
