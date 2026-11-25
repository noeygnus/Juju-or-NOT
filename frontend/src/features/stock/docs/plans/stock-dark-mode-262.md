# Plan — 주식 도메인 다크 모드 (S15P21A401-262)

브랜치: `feature/front/S15P21A401-262-darkmode`
Jira: `S15P21A401-262` "[FE] 주식 도메인 다크 모드 적용"

## 목표
담당 5개 화면(주식/자산/종목/랭킹/뉴스) + 챗봇에 다크 모드를 적용한다. **토글 버튼은 새로 안 만든다** — 홈 화면(`HomePage.tsx`)에 이미 있는 라이트/다크 토글의 상태(`localStorage["homeTheme"]`)를 그대로 읽어서 반영만 한다(사용자 결정, 2026-09-17).

## 배경 조사
- **기존 홈 다크모드 확인**: `HomePage.tsx`가 `localStorage["homeTheme"]`("light"|"dark")에 토글 상태를 저장하는데, 로비 배경 이미지/로고 `<img src>`만 바꾸는 용도라 CSS 변수나 전역 DOM 속성은 전혀 안 건드림(진짜 전역 테마 시스템 아님). `storage` 이벤트는 같은 탭에서 쓴 값 변경엔 안 울려서, 그것만으로 다른 화면에 실시간 반영은 못 함
- **색상 토큰화 상태**: `app/styles.css`의 `:root`에 이미 `--color-*` 토큰(주식 도메인 담당, 주석에 명시됨) 12개가 있고, 담당 화면 CSS에서 `var(--color-*)` 사용이 296곳으로 이미 잘 토큰화돼 있음. 근데 **카드 배경(`background: white`/`#fff`)은 토큰이 아니라 23개 파일에 직접 하드코딩**돼 있어서 이것만 변수로 바꾸면 대부분 커버됨(`--color-surface` 토큰 신설 필요, 지금은 없음)
- **차트는 CSS 변수로 자동 반영 안 됨**: `StockDetailPanel.tsx`/`RankingTrendChart.tsx`가 `lightweight-charts`에 색상을 JS 옵션으로 직접 넘김(`layout.background`, `grid`, 캔들 색 등) — 테마가 바뀌면 별도로 다시 적용해야 함. 다만 토글이 홈에만 있어서 "차트를 보면서 동시에 테마를 바꾸는" 상황 자체가 불가능(토글하려면 반드시 `/main`으로 이동해야 함) → 차트는 **컴포넌트 생성 시점에 한 번만** 현재 테마를 읽어 적용하면 충분(기존 `[detail !== null]` 1회성 설정 패턴과 동일 결)
- **헤더(`shared/ui/Header.tsx`)는 스코프 밖**: nav/프로필메뉴는 색상이 하드코딩(변수 아님)이고 3명 공용 파일이라, 이번엔 안 건드림 — 다크 모드 상태에서도 상단바는 라이트로 남음(알려진 제약으로 기록, 필요하면 팀 협의 후 별도 작업)

## 수정 파일
### `app/styles.css` (**공용 파일, 승인 필요**)
- `--color-surface`(카드 배경, 라이트 기본값 `#ffffff`) 토큰 신설
- `:root[data-theme="dark"]` 블록 추가, 아래 값으로 오버라이드:

| 토큰 | 라이트 | 다크 |
|---|---|---|
| `--color-text` | `#1c3044` | `#e8edf4` |
| `--color-text-muted` | `#6b7a8f` | `#98a6ba` |
| `--color-text-faint` | `#8493a5` | `#7a8699` |
| `--color-border` | `#dde5ed` | `#2a3441` |
| `--color-divider` | `#eef1f5` | `#232c38` |
| `--color-surface` | `#ffffff` | `#151b23` |
| `--color-surface-subtle` | `#f4f7fa` | `#1a2129` |
| `--color-sky-light` | `#f3fbff` | `#1c2733` |
| `--color-down` | `#175bbc` | `#4d9fff` |
| `--color-up`, `--color-primary`, `--color-gray-dark`, `--color-green` | 그대로 | 변경 없음(다크 배경에서도 대비 충분) |

- `:root`의 `color`/`background`(변수 아닌 직접 값)도 다크일 때 맞춰서 오버라이드

### `app/App.tsx` (**공용 파일, 승인 필요**)
- `AnalyticsRouteTracker`처럼 렌더링 없는 작은 컴포넌트(`ThemeSync` 또는 인라인 effect) 하나를 최상단에 추가 — `useLocation()`으로 라우트가 바뀔 때마다 `localStorage.getItem("homeTheme")`를 다시 읽어 `document.documentElement.dataset.theme`에 반영. 라우트 변경 시점에 재확인하는 이유: `storage` 이벤트가 같은 탭에서 안 울려서, "홈에서 토글 → 주식 화면으로 이동"하는 이 앱의 유일한 테마 변경 경로를 라우트 전환으로 감지하는 게 유일한 신뢰 가능한 지점

### 담당 화면 CSS 23개 파일
`background: white` / `background: #fff` → `background: var(--color-surface)`로 일괄 교체(스타일 값 자체는 그대로, 변수 참조로만 변경):
`stock/components/{AssetSummaryCard,HoldingSummaryCard,InvestmentRankingPreview,MarketBriefingCard,MarketOpenAlert,OrderForm,StockDetailPanel,StockListTable,StockRankingPreview}.css`, `assets/components/{AssetsDetailPanel,AssetsSummaryCard,DailyRecordPanel,PnlCalendar}.css`, `ranking/components/{RankingSearch,RankingTable,RankingTrendChart}.css`, `news/components/{NewsIssueDetailModal,NewsIssueList,NewsSessionBar,SessionPicker}.css`, `news/NewsDetailPage.css`, `chatbot/{ChatbotButton,ChatbotPanel}.css`

### `stock/components/StockDetailPanel.tsx`, `ranking/components/RankingTrendChart.tsx`
- 차트 생성 시점에 `document.documentElement.dataset.theme === "dark"`인지 한 번 읽어서, 다크면 `layout.background`/`grid`/캔들·영역·라인 색을 다크용 값으로 적용(라이트 하드코딩 값 옆에 다크 값 추가, 생성 시 분기)

## 이유
- 토글을 새로 안 만드는 이유: 사용자 결정 — 다크모드 전환은 홈에서만, 주식 도메인은 그 상태를 따라가기만 함
- `--color-surface`를 새로 만든 이유: 기존 `--color-surface-subtle`은 "살짝 다른 톤의 인셋 패널"(예: 통계 박스 안 배경) 용도라 의미가 다름 — 카드 자체의 배경은 새 토큰이 필요함
- 헤더/차트 실시간 반영/box-shadow 색 보정을 범위에서 뺀 이유: 각각 "공용 파일이라 팀 협의 필요", "토글이 홈에만 있어서 실시간 반영 자체가 불가능한 상황", "가독성엔 지장 없는 미세한 폴리싱"이라 이번 스코프에 비해 과함

## 안 할 일
- Header/ProfileMenu/nav 다크 모드 — 공용 파일, 팀 협의 필요(범위 밖)
- Game/Home/Profile(다른 팀원 담당 화면) 다크 모드 — 애초에 요청 범위 아님(홈은 이미 자체 방식 있음)
- box-shadow 색상(현재 `rgba(23, 64, 148, ...)` 하드코딩, 네이비 톤이라 다크 배경에서 잘 안 보일 수 있음) 별도 보정 — 카드 자체 배경/테두리로 구분은 되므로 이번엔 보류
- 차트 테마 실시간 전환(마운트 후 테마가 바뀌면 다시 그리기) — 위 이유로 불가능한 시나리오라 불필요
- `MarketStatusBar.css`의 트랙/카운트다운 등 나머지 하드코딩된 라이트 전용 스타일(`#fafafa`,`#f0efee`,`#ddd9d5`,`#bcb8b3`,`#d5d9de`,`#000`, 흰색 반투명 오버레이 등) — 배경 배너 이미지만 다크 대응하고 나머지는 범위 밖(사용자 확인, 2026-09-17). 다크에서 이 컴포넌트만 부분적으로 라이트 요소가 남아있을 수 있음, 필요하면 후속 작업
- `prefers-color-scheme` 미디어쿼리 기반 자동 감지 — 이 앱은 수동 토글 방식(홈 화면 결정)을 그대로 따름

## 테스트 방법
- `pnpm check`(lint+typecheck+build) 통과
- 홈에서 다크 토글 켜고 `/stock`,`/stock/list`,`/assets`,`/ranking`,`/news` 각각 이동해서 배경/텍스트/카드가 다크로 바뀌는지, 라이트로 되돌리면 원복되는지
- 차트(종목 상세 캔들/영역, 랭킹 변동그래프)가 다크 상태에서 생성됐을 때 배경/격자/텍스트가 다크에 맞게 나오는지
- 회귀: 라이트 모드일 때 기존 화면과 픽셀 단위로 동일한지(카드 배경이 `white`→`var(--color-surface)`로 바뀐 것뿐이므로 라이트 값은 그대로 `#ffffff`)
- 헤더/nav는 의도적으로 라이트로 남아있는 게 맞는지 확인(버그 아님)

## 구현 중 변경/발견된 부분 (Plan 대비)
- **차트 색상 로직을 공용 유틸로 분리**: `StockDetailPanel.tsx`/`RankingTrendChart.tsx` 둘 다 필요해서, `readThemeColor()`를 각자 로컬 함수로 두지 않고 `shared/lib/theme.ts`(신규)로 분리해 공유
- **하드코딩 hex가 기존 토큰값과 대부분 정확히 일치함을 확인** — `#f4f7fa`=`--color-surface-subtle`, `#eef1f5`=`--color-divider`, `#6b7a8f`=`--color-text-muted`, `#e5484d`=`--color-up`, `#175bbc`=`--color-down` 등. 그래서 차트는 다크/라이트 값을 따로 하드코딩하지 않고 `getComputedStyle`로 CSS 변수를 그대로 읽어오는 방식으로 구현(단일 소스 유지, 값 drift 방지)
- **배너 이미지 복구**(사용자 요청, 범위 추가): `StockBanner.tsx`가 "이미지 임시 삭제" 상태였던 걸 이번에 복구하면서 라이트/다크 분기 추가(`stock_banner_light.png`/`stock_banner_dark.png`, CSS `:root[data-theme="dark"]` 선택자로 전환, JS 불필요)
- **`MarketStatusBar.css`도 같은 배너 이미지를 쓰고 있어서 배경 이미지 줄만 다크 대응**(사용자 승인, 2026-09-17) — 트랙/카운트다운 등 나머지 하드코딩된 라이트 전용 스타일은 범위 밖으로 유지(안 할 일에 추가)

## 상태
```
implementation: complete
verification: eslint/tsc --noEmit/build-nolog 통과, 브라우저 다크 토글 수동 확인 필요
commit: pending
next_task: -
```
