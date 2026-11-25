# CLAUDE.md — 주식 도메인 (S15P21A401 FE)

> 이 파일은 `frontend/src/features/stock/` 작업 시 로드되는 개인 작업 규칙이다. `frontend/src/features/assets|ranking|news/`는 형제 폴더라 각자 `@../stock/CLAUDE.md`로 이 파일을 import한다. `frontend/CLAUDE.md`(루트)는 여기로 안내하는 라우터일 뿐 규칙을 담지 않는다.

## Scope
주주될래말래는 러닝 퀴즈 게임(Phaser)과 과거 실제 주가 데이터 기반 모의투자를 결합한 SSAFY 15기 특화 프로젝트다.
그중 **주식 프론트엔드 6개 화면/기능(주식 메인 / 자산 / 종목(목록·상세·매수/매도) / 랭킹 / 뉴스 / 챗봇)**을 담당한다. (챗봇 포함 확정: 2026-09-09)
사용자는 게임으로 투자 자금을 획득하고, 모든 사용자가 공유하는 Market Clock 기반 압축 거래일(실 15분 = 게임 1일) 안에서 매수/매도를 진행한다.
1차 배포일: 2026-09-14. (2026-09-10 갱신, 원래 09-11이었으나 연기됨)

## 문서 구성 (`src/features/stock/docs/`)
| 파일 | 용도 | 언제 읽나 |
|---|---|---|
| `PHASE.md` | 전체 로드맵. Phase/Task 목록, 우선순위(P0/P1/P2), **상태 컬럼이 "지금 뭘 하고 있는지"의 단일 소스** (대기/Plan 작성됨/진행중/완료) | 세션 시작 시 항상 |
| `plans/<task-slug>.md` | Task 하나의 전체 Plan (목표/수정파일/이유/순서/테스트방법/안할일/상태). 한 번 쓰면 덮어쓰지 않고 영구 보존 | `PHASE.md`에서 다음 Task를 찾은 뒤, 그 Task를 시작하기 전 |
| `PROGRESS.md` | 완료된 Task들의 결과 로그 (뭘 구현했는지/테스트 결과/남은 작업). 최신이 위 | 이전 작업 이력 확인할 때 |
| `SOURCES.md` | Jira/Notion/Figma 원본 스냅샷(URL+실제 텍스트). 외부 도구 접근 안 될 때 대체 참고용 | Jira MCP 등 접근 불가할 때, 또는 원본 URL 필요할 때 |
| `STRUCTURE.md` | 폴더/파일이 뭔지, 소유권, import 방향 | 새 파일 어디 둘지 헷갈릴 때 |

`PLAN.md`는 없다 — `PHASE.md` 상태 컬럼과 중복이라 삭제, 통합했다.

## Task 상태 표기법
git 쓰기 명령을 사람이 직접 실행하는 구조라(아래 참고), "구현 완료"와 "커밋 완료"가 항상 같은 시점이 아니다. Task 상태를 적을 때는 아래 네 값을 분리해서 기록한다 (`plans/<task-slug>.md`의 `## 상태`에 이 형식 사용):
```
implementation: complete | in-progress | not-started
verification: passed | failed | not-run
commit: done | pending | n/a
next_task: <다음 Task 이름>
```

## Tech Stack
- Frontend: React 19.2 (TypeScript), React Router v7, Phaser 4 (게임 화면 전용, 이 도메인에서는 사용 안 함)
- Build: Vite 6
- Package manager: pnpm
- Lint: ESLint (flat config, `eslint.config.mjs`) — 3명 공용, recommended 룰 + react-hooks만, 스타일 강제 규칙 없음

### 추가 스택 (주식 도메인 전용, 확정)
필요한 Task 시점에 그때그때 설치한다 (미리 다 깔지 않음).
- HTTP 클라이언트: 별도 라이브러리 없이 `fetch` + 얇은 wrapper (인증 헤더 처리용)
- 실시간 데이터: `@stomp/stompjs` — API가 `SUBSCRIBE /topic/...`, `/user/queue/...` 형태의 STOMP 프로토콜이라 필수. sockjs-client는 안 씀
- 차트(종목 주가차트/자산 미니차트/랭킹 순위변동): `lightweight-charts` — 캔들스틱+라인 둘 다 지원, OHLC 데이터를 그대로 사용
- 캘린더(일별 손익): 라이브러리 없이 커스텀 그리드
- 상태/데이터 fetching: `@tanstack/react-query` — 종목/포트폴리오/랭킹 등 여러 화면에서 겹치는 REST 데이터 캐싱 + loading/error 보일러플레이트 축소. WebSocket(STOMP) 수신 시 `queryClient.setQueryData`로 캐시 갱신하는 패턴 사용

## Commands
- install: `pnpm i`
- dev: `pnpm dev-nolog` (포트 8080, `vite/config.dev.mjs`)
- lint: `pnpm lint`
- typecheck: `pnpm typecheck` (`tsc --noEmit`) — `pnpm build-nolog`는 vite/esbuild 빌드라 타입 에러를 안 잡을 수 있어 별도로 돈다
- build: `pnpm build-nolog` (`vite/config.prod.mjs`)
- **한 번에 다 검증**: `pnpm check` (lint → typecheck → build-nolog 순서로 실행, 하나라도 실패하면 중단)
- test: 설치된 테스트 프레임워크 없음 (Vitest 미설치). 새로 도입 시 먼저 팀과 상의 후 승인받는다.

## Code Style
- TypeScript 사용, `tsconfig.json` 기준 strict 모드 (`noUnusedLocals`, `noUnusedParameters` 등 포함).
- 함수형 컴포넌트, `export function XxxPage()` 형태로 named export (default export 지양).
- 폴더 구조는 화면(도메인) 단위로 평평하게: `stock/`, `assets/`, `ranking/`, `news/`(, 추후 `chatbot/`) 형제 폴더. `stock/` 내부는 `pages/`, `components/`, `api/`로 하위 분리 (`profile` 참고).
- 스타일은 컴포넌트별 `.css` 파일을 같은 폴더에 두고 import (`import "./HomePage.css"`).
- 들여쓰기 4칸, 세미콜론 사용, 큰따옴표.
- 한글 UI 텍스트, 접근성 속성(`aria-*`, `role`, `sr-only`)을 신경 쓴다.
- API 호출은 각 폴더의 `api/`에 작성한다 (아직 API 연동 레이어 없음 — 신설 시 이 규칙을 따른다).
- 공통 컴포넌트/로직 재사용 시 `src/shared/`를 참고한다 (`shared/ui/Header.tsx`).
- Brand Primary 컬러: `#2B8CFE`.
- Pretendard: 서비스 화면 기본 폰트.

## Security Rules
- `.env` 파일은 수정하지 않는다.
- 인증키, DB 연결정보는 코드에 직접 작성하지 않는다 (환경변수 사용).
- **사전 승인된 라이브러리**(재승인 없이 바로 설치 가능): `@stomp/stompjs`, `lightweight-charts`, `@tanstack/react-query`, ESLint 관련 패키지(`eslint`, `typescript-eslint`, `eslint-plugin-react-hooks`, `eslint-plugin-react-refresh`, `@eslint/js`, `globals`). 이 목록에 없는 새 라이브러리는 승인 후 추가한다.
- 배포 명령은 명시적 승인 없이 실행하지 않는다.

## 작업 루프

### 작업 시작 시
1. `git branch --show-current`, `git status`, `git log --oneline -5`로 현재 상태 확인 (staged/unstaged/untracked가 섞여 있을 수 있으니 꼭 확인)
2. `src/features/stock/docs/PHASE.md` → 지금 Task(상태 컬럼 확인) → 해당 `src/features/stock/docs/plans/<task-slug>.md` → `src/features/stock/docs/PROGRESS.md` 순서로 읽기
3. 관련 Jira Story의 Acceptance Criteria 확인 (Epic #12 투자, #13 뉴스/투자정보, #14 AI, #15 랭킹/경쟁). Jira MCP 접근 불가 시 `src/features/stock/docs/SOURCES.md` 스냅샷 대체 참고 (조회 시점 기준이니 가능하면 재조회)
4. 기존 코드가 문서 내용과 실제로 일치하는지 확인한다 (문서가 이상적인 상태를 적어놓고 코드는 다를 수 있음)
5. 수정 전 `pnpm check` 한 번 돌려서 베이스라인(지금 이미 깨져있는 게 있는지) 확인
6. `src/features/stock/docs/plans/<task-slug>.md`에 Plan(목표/수정파일/이유/순서/테스트방법/안할일)을 작성하고 승인받는다. **Plan에 명시되어 승인된 파일(공용 파일 포함)은 해당 Task 동안 다시 승인을 묻지 않는다** — Plan에 없던 파일을 새로 건드릴 때만 다시 묻는다.
7. 이번 Task/Phase 범위만 구현한다. 다른 Phase 작업을 미리 손대지 않는다.

### 작업 종료 시 (완료 기준/Definition of Done)
Agent의 "다 됐습니다"가 아니라 이 목록으로 완료 여부를 판단한다.
- [ ] 전체 diff를 스스로 검토했다 (관련 없는 파일 변경 없는지)
- [ ] `pnpm check` 통과 (lint + typecheck + build)
- [ ] `pnpm dev-nolog`로 실제 화면에서 동작 확인함 (수동 확인 없이 "될 것 같다"로 끝내지 않음)
- [ ] 기존 기능(다른 라우트/화면)에 회귀 없음을 직접 확인함
- [ ] `src/features/stock/docs/PROGRESS.md`에 결과 기록, `plans/<task-slug>.md`의 `## 상태`(위 4개 필드) 갱신, `PHASE.md`의 해당 Task 행 상태 갱신
- [ ] 남은 문제와 다음 Task를 기록함 (`PROGRESS.md`의 "남은 작업" 또는 plan의 `next_task`)

## Workflow Rules
- 한 번에 하나의 Task(=브랜치 1개)만 구현한다.
- `src/features/stock/` 밖의 파일(예: `App.tsx`, `ProfilePage.tsx`, 다른 팀원 담당 폴더)을 수정해야 하면 먼저 이유를 설명하고 승인을 받는다 (단, Plan 승인 규칙대로 한 번 승인되면 그 Task 동안은 재질문하지 않음).
- 문서(PROGRESS/PHASE/STRUCTURE/SOURCES/plans 등)는 전부 `src/features/stock/docs/` 안에만 작성한다. `frontend/README.md`, `src/features/README.md` 같은 3명 공용 문서는 별도 승인 없이 수정하지 않는다.
- 커밋 메시지 형식: `[Front] type: 설명` (type: `feat`/`fix`/`design`/`chore` 등). 커밋 메시지 자체엔 Jira 키를 넣지 않는다 — 브랜치명에 이미 포함되어 있고, Jira 연결은 MR 설명에서 한다.
- MR은 제목/설명(`## 개요`, `## 수정한 부분`, `## 테스트`, `Closes S15P21A401-XXX`)까지 초안 작성한다. MR 오픈(생성 버튼)과 머지는 사람이 직접 한다. MR이 머지되면 GitLab-Jira 연동으로 해당 이슈가 자동 Done 처리된다.
- **git 쓰기 명령(`add`/`commit`/`push`/`merge`/`checkout` 등)은 어떤 경우에도 Claude가 직접 실행하지 않는다.** `status`/`diff`/`log`/`branch --show-current` 같은 읽기 명령만 실행 가능. 쓰기 명령은 항상 정확한 명령어 텍스트로 제시하고, 실행은 사용자가 직접 한다 (사용자가 "진행해"라고 해도 마찬가지). 자세한 절차는 개인 skill `commit`, `mr` 참고.

## Domain Notes
- Market Clock: 서버 기준 공용 시계, 사용자 접속 여부와 무관하게 진행. 시세는 서버 재계산이 원칙이며 **클라이언트가 독립적으로 시간을 계산(예: 로컬 `setInterval` tick만으로 카운트다운)하지 않는다** — 더미 단계에서도 "서버가 주기적으로 현재 시각을 알려주는" 패턴을 흉내내야 한다. (과거 이 원칙과 충돌하는 초안이 있었음 — `docs/plans/phase1-t1-market-status-balance.md` 참고, 착수 전 재검토 필요)
- 실시간 데이터(시세, 체결 결과, 자산 평가)는 WebSocket(SUBSCRIBE), 그 외는 REST.
- 뉴스 / AI 브리핑 / 챗봇 API는 스펙 미확정. 더미 데이터 기반으로 UI를 우선 구현하고, 실제 API 연동 시 교체하기 쉽도록 인터페이스를 분리해서 설계한다.
- 랭킹은 수익 금액 + 수익률만 사용한다 (게임/주식 손익 분리 없음).

## 일정 관련 컷라인
1차 배포일 2026-09-14로 연기됨 (2026-09-10 기준). 최신 우선순위(P0/P1/P2)는 `src/features/stock/docs/PHASE.md` 상단 "일정 재검토" 섹션이 기준이다 (이 파일에 중복 기록하지 않음).
핵심만 요약: 정보성 위젯보다 핵심 매매 흐름(종목목록→상세→매수매도→보유자산)을 P0로 먼저 완성한다.
