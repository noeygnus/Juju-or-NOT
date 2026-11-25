# PLAN — Task 0: 주식화면 공통 레이아웃 (S15P21A401-150)

## 상태
```
implementation: complete
verification: passed (pnpm check 2026-09-09 기준 통과)
commit: pending (이전 커밋은 reset --soft로 취소, 코드는 working tree에 그대로 있음 — 아래 "커밋 그룹" 대로 재커밋 예정)
next_task: phase1-t2 (종목목록 & 실시간순위)
```

## 목표
주식/랭킹/뉴스 화면이 공통으로 쓸 상단 헤더(nav 5탭 + 알림벨 + 프로필/잔액 드롭다운)와 진입 라우트를 만든다.
Header는 3명 공용 컴포넌트라 수정 시 승인받음. 단, 실제로 노출되는 건 `/stock`, `/ranking`, `/news`뿐 — `App.tsx`의 `ServiceLayout`이 `/main`(홈), `/game`, `/mypage`에서는 Header를 아예 숨기고(`isFullScreen`), `/login`은 애초에 `ServiceLayout` 밖의 라우트라 Header가 렌더되지 않는다. 즉 게임/로그인 화면에는 이 변경이 실제로 영향을 주지 않는다 (아래 20행 참고, 이전 버전에서 "게임/로그인에도 반영된다"고 잘못 적었던 부분 수정, 2026-09-09).

## 배경 / 참고
- Jira `S15P21A401-150`: 설명(Acceptance Criteria) 없음, 제목만 "[FE] 주식화면 공통 레이아웃 구현" (조회 시점: 2026-09-09, 상태 진행중, 담당 장혜진)
- Figma "주식 메인" (`fileKey=HOGjegknIZ5eK7YWrZCRd0`, `node-id=485:2789`) 스크린샷 기준 헤더 구조 확인: 로고 + nav(홈/주식/게임/랭킹/뉴스) + 알림벨 + 프로필(아바타/닉네임/코인잔액/드롭다운)
- 당시 `shared/ui/Header.tsx`는 nav 3개(메인/게임/모의투자)뿐이고 알림벨/프로필이 없었음. 프로필 드롭다운은 `HomePage.tsx`에만 별도 구현되어 있었음

## 수정/생성 파일
| 파일 | 작업 | 이유 |
|---|---|---|
| `src/shared/ui/ProfileMenu.tsx` | 신규 | `HomePage.tsx`의 프로필 드롭다운(닉네임 localStorage, 클릭외부/ESC 닫힘, 마이페이지/로그아웃 이동)을 공통 컴포넌트로 추출 |
| `src/features/home/HomePage.tsx` | 수정 | 기존 인라인 드롭다운 로직을 `ProfileMenu`로 교체 |
| `src/shared/ui/Header.tsx` | 수정 | nav를 홈/주식/게임/랭킹/뉴스 5탭으로 변경 + 알림벨 아이콘 + `ProfileMenu` 삽입. **주의**: `App.tsx`의 `ServiceLayout`이 `/main`, `/game`, `/mypage`에서는 Header 자체를 숨기므로(`isFullScreen`), 실제 노출 라우트는 `/stock`, `/ranking`, `/news`, 그리고 향후 추가되는 non-fullscreen 라우트뿐 |
| `src/app/styles.css` | 수정 | 새 헤더 요소(잔액 pill, 벨, 드롭다운) 스타일 |
| `src/features/ranking/RankingPage.tsx` | 신규 | 기존 `StockPage.tsx`와 동일한 형태의 placeholder |
| `src/features/news/NewsPage.tsx` | 신규 | 위와 동일 placeholder |
| `src/app/App.tsx` | 수정 | `/ranking`, `/news` 라우트 등록 |

## 구현 순서
1. `ProfileMenu` 컴포넌트 추출 → `HomePage`에 적용해서 기존 동작(닉네임 표시, 로그아웃 등) 그대로인지 먼저 확인
2. `Header.tsx`에 5탭 nav + 알림벨 + `ProfileMenu` 삽입
3. `RankingPage`/`NewsPage` placeholder 생성 + `App.tsx` 라우트 등록
4. 빌드 + dev 서버로 각 라우트 확인

## 테스트 방법
- `pnpm check` (lint+typecheck+build) 통과
- `pnpm dev-nolog`로 `/main`, `/stock`, `/stock/list`, `/stock/list/:code`, `/assets`, `/ranking`, `/news`, `/game`, `/mypage` 각각 접속
- nav 5탭 클릭 시 라우팅/active 하이라이트 정상 확인
- 홈 화면 프로필 드롭다운 동작 회귀 없는지 확인 (리팩터 전후 비교)

## 예상 리스크
- `HomePage` 리팩터링 중 기존 동작이 깨질 가능성 → 리팩터 전/후 직접 비교로 완화
- 알림벨은 백엔드 없어서 정적 아이콘만 (클릭 동작 없음, 이번 Task 스코프 아님)

## 이번 Task에서 하지 않을 일
- 시장상태바/카운트다운 (Phase1 T1 몫)
- 잔액 실제 API 연동 (지금 있는 정적 값 그대로 유지)
- Ranking/News 페이지 내부 실제 콘텐츠 (Phase4/5 몫)

## 추가 (재커밋 전 확장, 2026-09-09)
Phase1 T2 시작 전에 라우트 스캐폴딩을 미리 잡아둠:
- `src/features/stock/StockPage.tsx` → `src/features/stock/pages/StockPage.tsx`로 이동 (컨벤션 정리)
- `src/features/stock/pages/StockDetailPage.tsx` 신규 — `/stock/:code`, placeholder (Phase2 T1/T2 몫)
- `App.tsx`에 `/stock/:code`, `/assets` 라우트 추가, import 경로 갱신
- `pnpm lint`, `pnpm build-nolog` 통과 확인

## 추가 2 (폴더 구조 재조정, 2026-09-09)
사용자가 화면별 폴더 구조를 다시 검토, 최종적으로 "화면(도메인) 하나당 폴더 하나, 전부 평평하게" 원칙(기존 `auth/`,`game/`,`home/`,`profile/` 컨벤션과 동일)으로 정리:
- `src/features/assets/AssetsPage.tsx` 신규 — Portfolio API가 Stock API와 별개 도메인이라 `stock/pages/`가 아닌 독립 최상위 폴더로 분리
- `ranking/`, `news/`는 이미 독립 폴더였으므로 그대로 유지
- **발견한 문제**: `CLAUDE.md`가 `stock/`에만 있어서 형제 폴더(`assets/`,`ranking/`,`news/`)에선 자동 로드가 안 됨 → 각 폴더에 `@../stock/CLAUDE.md` 한 줄짜리 import용 CLAUDE.md 추가로 해결 (Claude Code 공식 `@import` 문법, 세션 시작 시 인라인 확장됨)
- 챗봇(#124~126) 담당 범위 포함 여부는 아직 미확정 — 확정되면 `src/features/chatbot/`도 동일 패턴(독립 폴더 + import용 CLAUDE.md)으로 추가

## 추가 3 (하네스 보강 + 라우트/nav 최종 확정, 2026-09-09)
- 하네스 리뷰 반영: `frontend/CLAUDE.md`(루트, 라우터 전용) 신규, `package.json`에 `typecheck`/`check` 스크립트 추가, `stock/CLAUDE.md`를 시작/종료 루프+구조화된 상태(`implementation/verification/commit/next_task`)로 재정리
- **라우트 최종 확정**: "주식 메인"(대시보드, `/stock`, Phase1 T1)과 "종목 목록+상세+매수매도"(통합 1페이지, `/stock/list` + `/stock/list/:code`, Phase1 T2+Phase2)가 서로 다른 화면임을 사용자가 명확히 함 — `StockDetailPage`를 없애고 대신 `StockListPage.tsx` 신규(목록+상세 통합), `StockPage.tsx`는 대시보드 placeholder로 원복
- **Header nav 최종 확정**: 게임/주식/뉴스/자산/랭킹 순서 (사용자 지정), "홈" 탭 제거(로고가 `/main` 링크 역할), "자산" 탭 신규 추가
- `App.tsx` 라우트: `/stock`(대시보드), `/stock/list`, `/stock/list/:code`(목록+상세), `/assets`, `/ranking`, `/news`
- `pnpm check` 통과 확인
