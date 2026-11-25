# STRUCTURE — 주식 도메인 관련 폴더/파일 설명

Task 0 기준. 새 Task가 추가한 폴더/파일은 이 문서에도 이어서 추가한다.

## 폴더

| 경로 | 설명 |
|---|---|
| `src/features/stock/` | 주식 메인(대시보드, `/stock`) + 종목 목록·상세·차트·매수매도(통합 1페이지, `/stock/list`). Stock 데이터를 공유하는 두 화면만 여기 있음 |
| `src/features/stock/docs/` | 이 도메인 전체(주식+자산+랭킹+뉴스+챗봇) 계획/진행 문서 (`PHASE.md`, `PROGRESS.md`, `STRUCTURE.md`, `SOURCES.md`, `plans/`). 문서만 여기 모아두고, 코드는 아래처럼 화면별로 분리 |
| `src/features/stock/CLAUDE.md` | 이 사용자 작업 시 Claude Code가 로드하는 도메인 규칙 (기술스택/컨벤션/워크플로) 원본. `assets/`, `ranking/`, `news/`는 형제 폴더라 자동으로 안 불러와지므로, 각 폴더에 `@../stock/CLAUDE.md` 한 줄짜리 CLAUDE.md를 둬서 import (Claude Code 공식 `@import` 문법) |
| `src/features/assets/` | 자산 화면. Portfolio API 도메인이라 `stock/`과 분리 (Task 0에서는 placeholder만, Phase 3에서 실제 구현) |
| `src/features/ranking/` | 랭킹 화면 (Task 0에서는 placeholder만, Phase 5에서 실제 구현) |
| `src/features/news/` | 뉴스 화면 (Task 0에서는 placeholder만, Phase 4에서 실제 구현) |
| `src/shared/ui/` | 3명 FE 공용 컴포넌트. 이 폴더 파일을 고치면 다른 팀원 화면에도 영향감 |
| `src/app/` | 라우터(`App.tsx`)와 전역 스타일(`styles.css`). 공용 |

## 파일 (Task 0에서 새로 만들거나 수정한 것)

| 파일 | 상태 | 역할 |
|---|---|---|
| `src/shared/ui/Header.tsx` | 수정 | 상단 헤더. nav 5탭(게임/주식/뉴스/자산/랭킹, "홈" 탭은 없음 — 로고가 `/main` 링크 역할) + 알림벨 + `ProfileMenu` (2026-09-09: 자산 탭 추가 + 순서 변경). **"전체" 화면에 뜨는 게 아님** — `App.tsx`의 `ServiceLayout`이 `/main`(홈), `/game`, `/mypage`에서는 `isFullScreen`으로 판단해 Header를 아예 숨김. 실제 노출 라우트: `/stock`, `/stock/list`, `/assets`, `/ranking`, `/news` (그리고 향후 추가되는 non-fullscreen 라우트) |
| `src/shared/ui/ProfileMenu.tsx` | 신규 | 아바타/닉네임/잔액 + 드롭다운(마이페이지/로그아웃). `Header`와 `HomePage` 둘 다 사용 |
| `src/app/App.tsx` | 수정 | 라우트 정의. `/ranking`, `/news`, `/stock/:code`, `/assets` 추가 |
| `src/features/stock/components/MarketOpenAlert.tsx`(+`.css`) | 신규 | 현재 시장 브리핑을 비-풀스크린 서비스 화면에 강제 표시. 세션 이슈 요약, 지연 상세 조회, 읽음/뉴스 이동 처리 담당 |
| `src/features/stock/api/localBriefingRead.ts` | 신규 | 마지막으로 읽은 `gameDayNo:sessionNo` 키를 `localStorage`에 저장·조회하는 브리핑 읽음 상태 유틸 |
| `src/app/styles.css` | 수정 | 헤더/프로필메뉴 전역 스타일 추가 |
| `src/features/home/HomePage.tsx` | 수정 | 자체 구현이던 프로필 드롭다운을 `ProfileMenu`로 교체 |
| `src/features/home/HomePage.css` | 수정 | 프로필 관련 선택자를 `ProfileMenu`의 클래스명에 맞게 재타깃 (스타일 값은 그대로) |
| `src/features/ranking/RankingPage.tsx` | 신규 | 랭킹 화면 placeholder |
| `src/features/news/NewsPage.tsx` | 신규 | 뉴스 화면 placeholder |
| `src/features/stock/pages/StockPage.tsx` | 이동 | 기존 `stock/StockPage.tsx`를 컨벤션대로 `pages/`로 이동. **주식 메인 대시보드** (`/stock`, Phase1 T1 — 시장상태/자산요약/종목순위 미리보기 등, 지금은 P1 보류) |
| `src/features/stock/pages/StockListPage.tsx` | 신규 | **종목 목록+상세+매수매도 통합 1페이지** (`/stock/list`, `/stock/list/:code`, Phase1 T2 + Phase2, P0). Notion 원본 "종목(목록+상세+매수매도 통합 1페이지)" 반영. `useParams`로 `:code` 있으면 상세 패널도 같이, 없으면 목록만. 별도 상세 페이지는 안 둠 (2026-09-09 확정) |
| `src/features/assets/AssetsPage.tsx` | 신규 | 자산 화면 placeholder (`/assets`, Phase3 몫). Portfolio API는 Stock API와 별개 도메인이라 `stock/`이 아닌 독립 폴더로 분리 (2026-09-09 재조정) |
| `src/features/assets/CLAUDE.md`, `src/features/ranking/CLAUDE.md`, `src/features/news/CLAUDE.md` | 신규 | `@../stock/CLAUDE.md` 한 줄만 있는 import 전용 파일 (2026-09-09 추가) |
| `eslint.config.mjs` | 신규 | ESLint flat config (3명 공용, typescript-eslint + react-hooks recommended) |

## 소유권 & import 방향
"주식 담당 범위(5개 화면)"는 코드상 `stock`/`assets`/`ranking`/`news` 4개의 독립된 feature 폴더로 나뉘어 있다. 착각하기 쉬운 지점이라 명시한다.

| 폴더 | 소유자 | 다른 폴더에서 이 폴더를 import 해도 되나 | 이 폴더에서 다른 폴더를 import 해도 되나 |
|---|---|---|---|
| `src/features/stock/` | 이 사용자(장혜진) | O (다른 팀원 화면이 종목 정보를 써야 하면) | `shared/` O. `news/`, `ranking/`은 컴포넌트 재사용 목적이면 O (예: 종목 상세의 "관련 뉴스" 섹션이 `news/`의 컴포넌트를 가져다 쓰는 경우), 그 외엔 지양 |
| `src/features/assets/` | 이 사용자 | O | `shared/` O, `stock/`은 종목 현재가 등 조회 목적이면 O, 그 외엔 지양 |
| `src/features/ranking/` | 이 사용자 | O | `shared/` O, `stock/`은 지양 |
| `src/features/news/` | 이 사용자 | O | `shared/` O, `stock/`은 지양 (역방향 의존 피하기) |
| `src/features/profile/`, `src/features/home/`, `src/features/auth/`, `src/features/game/` | 다른 팀원 2명 | — | 이 사용자가 직접 수정할 땐 사전 승인 필요 (아래 CLAUDE.md 규칙 참고) |
| `src/shared/` | 3명 공용 | 누구나 O | — |

원칙: `stock`/`assets`/`ranking`/`news` 서로는 되도록 독립적으로 유지하고(순환 의존 방지), 정말 필요할 때만 컴포넌트를 재사용한다. 공용 로직/컴포넌트는 `shared/`로 올린다.

## 참고
- `src/features/stock/pages/StockPage.tsx`는 아직 placeholder 그대로 (Phase 1 T2에서 실제 내용으로 교체 예정)
- `frontend/README.md`, `src/features/README.md`(3명 공용 루트 문서)는 아직 `assets/`, `ranking/`, `news/` 폴더가 반영 안 된 상태. 필요하면 별도로 업데이트 여부를 결정한다
