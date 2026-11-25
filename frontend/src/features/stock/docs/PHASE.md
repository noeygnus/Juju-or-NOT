# PHASE — 주식 도메인 (S15P21A401 FE)

1차 배포일: ~~2026-09-11~~ → **2026-09-14로 연기됨 (2026-09-10 갱신)**. 총 6 Phase, 4 Epic(#12 투자, #13 뉴스/투자정보, #14 AI, #15 랭킹/경쟁), Task 0 + 16 Task, Story 28개 매핑 (100% 커버).
출처: Notion "FE 하네스 엔지니어링 & MCP 개발환경 설계" 문서 9~10번 섹션 (Claude Code 레포 조사 + Jira JQL 재검증 완료) + 챗봇(Phase 6) 2026-09-09 범위 확정 후 추가.

브랜치 컨벤션: `feature/front/S15P21A401-대표스토리번호-설명` (각 Task의 첫 번째 커버 Story 기준)
Task 상태: `대기` / `Plan 작성됨` / `진행중` / `완료`

## ⚠️ 일정 재검토
- **2026-09-09**: 배포까지 이틀이라 P0(핵심 매매 세로 흐름)만 마지노선으로 잡고 나머지는 P1/P2로 미룸.
- **2026-09-10 갱신**: 배포일이 09-14로 연기되어 실질 개발일이 3~4일 늘어남. P0는 사실상 거의 끝났고(Task0/#151/#154 구현 완료, 자산 페이지만 남음), **P1(거래내역·장마감결과, 손익캘린더)까지는 여유 있게 스코프에 포함**한다. P2(뉴스/랭킹/챗봇)도 페이스가 유지되면 도전 가능 — 다만 아직 마지노선으로 확정하진 않음.
- **2026-09-10 추가 갱신**: P0 전체(Task0/#151/#154/#164) 구현 완료. Phase3 T1·T2(보유자산+거래내역, `#164`로 통합)까지 끝나서 남은 P1은 T3(손익캘린더)뿐.

**실행 순서(P0, 마지노선)**: Task 0(재작업) → Phase1 T2(종목목록) → Phase2 T1(종목상세) → Phase2 T2(매수/매도) → Phase3 T1(보유자산)
**P1(연기 후 스코프에 포함)**: Phase1 T1(시장상태바, 이미 완료), Phase3 T2(거래내역·장마감결과), Phase3 T3(손익캘린더)
**P2(시간 되면 도전, 아직 확정 아님)**: Phase4(뉴스), Phase5(랭킹), Phase6(챗봇)

> **2026-09-09 갱신**: 사용자가 Jira에 `S15P21A401-151`([FE] 주식 메인 페이지 UI 구현, Highest 우선순위)을 새로 만들고 Phase1 T1을 P0보다 먼저 진행하기로 함 — 계획된 P0 순서와 다르게 가는 것을 인지하고 진행. Plan: `docs/plans/stock-main-ui-151.md`

- Phase1 T1을 통째로 미루더라도, Phase2 T2(매수/매도)에는 "투자 가능 자금"(#112) 값이 필요하다 → Phase2 T2 Plan에서 이 값을 더미로 인라인 처리(별도 컴포넌트/모듈 없이)하고, 나중에 Phase1 T1이 실제로 구현될 때 공용 API/컴포넌트로 승격한다.
- 이 표의 각 Task 행에도 우선순위(P0/P1/P2)를 표시해뒀다.

## Task 0 (선행 작업, Phase 1보다 먼저)
| 우선순위 | Phase | Epic | Task | 내용 | 브랜치 | 커버 Story | 상태 |
|---|---|---|---|---|---|---|---|
| P0 | 0. 공통 (선행) | 확인 필요 | [FE] 주식화면 공통 레이아웃 구현 | 헤더(nav 5탭: 게임/주식/뉴스/자산/랭킹 + 프로필/잔액, 알림벨은 제거됨) + Ranking/News/Assets/StockList placeholder 라우트(`/ranking`,`/news`,`/assets`,`/stock/list`,`/stock/list/:code`). 이후 모든 Phase가 이 레이아웃/라우트 위에 얹힘 | `feature/front/S15P21A401-150-stock-common-layout` | #150 | 완료 (dev에 머지됨) |

## Phase 1 — 주식 메인 (`/stock`, 대시보드)
| 우선순위 | Task | 내용 | 브랜치 | 커버 Story | 상태 |
|---|---|---|---|---|---|
| **P1→우선 진행** | T1. 시장상태/투자금요약/실시간 주목 종목/투자 랭킹/시장 브리핑 미리보기 (Jira `#151` "[FE] 주식 메인 페이지 UI 구현"로 재발행) | `/stock` 대시보드: 배너 → 시장상태바(폴링) → (투자가능자금 \| 실시간 주목 종목 Top5) → (투자 랭킹 Top5 \| 오늘의 시장 브리핑). 참고 이미지("주식 메인.png") 기준으로 Phase4/5 소관 위젯도 미리보기 형태로 포함(전부 mock). `#109`(실시간 종목 순위)는 이 미리보기로 충족, `#127/#128`(투자 랭킹)·`#122`(브리핑)은 미리보기 수준으로 일부 충족 — 전체 도메인 페이지(`/ranking`,`/news`)는 각자 Phase에서 별도 구현. Plan: `docs/plans/stock-main-ui-151.md` | `feature/front/S15P21A401-151-stock-main-layout` | #107, #112, #109, #151 | 완료 (커밋 대기) |
| **완료** | T2. 종목 전체 목록 (Jira `#154` "[FE] 주식 종목 목록 및 차트 구현"로 재발행) | **`/stock/list` 페이지의 전체 목록**. `StockListTable.tsx`로 구현, `StockListPage.tsx` placeholder 대체 | `feature/front/S15P21A401-154-stock-list-chart` | #108, #154 | 완료 (커밋 대기) |

## Phase 2 — 종목 (`/stock/list`, `/stock/list/:code` — Phase1 T2와 같은 페이지의 상세 부분)
| 우선순위 | Task | 내용 | 브랜치 | 커버 Story | 상태 |
|---|---|---|---|---|---|
| **완료** | T1. 상세(정보·현재가·차트) — `#154`에 T2와 함께 포함됨 | `/stock/list`에서 종목 선택 시 같은 페이지 안에 뜨는 상세 패널(`StockDetailPanel.tsx`). `lightweight-charts` 캔들스틱 차트, code 기반 시드로 값 고정. Plan: `docs/plans/stock-list-chart-154.md` | `feature/front/S15P21A401-154-stock-list-chart` | #110, #139, #111, #154 | 완료 (커밋 대기) |
| **완료 (UI만)** | T2. 매수/매도 주문 — 결국 `#154` 작업 중에 함께 구현됨(레퍼런스 이미지에 매수 폼이 같이 있어서) | `OrderForm.tsx`. 폼/검증/예상금액 다 동작하나 **실제 체결·잔고 반영 없음** (Order API 없음, 전역 상태 없음) — 제출하면 mock 확인 문구만 뜸. 실 연동은 별도 후속 작업 | `feature/front/S15P21A401-154-stock-list-chart` | #113, #114, #154 | 완료 (커밋 대기, 부분) |

## Phase 3 — 자산
| 우선순위 | Task | 내용 | 브랜치 | 커버 Story | 상태 |
|---|---|---|---|---|---|
| **완료** | T1. 보유 자산 요약 — Jira `#164` "[FE] 자산 페이지 레이아웃 및 보유종목, 거래내역 구현"로 재발행 | `/assets`: 배너 → 내 자산 현황(총자산/총손익/총수익률/전일대비) → 보유 종목 리스트(평가손익 등). Plan: `docs/plans/assets-layout-164.md` | `feature/front/S15P21A401-164-assets-layout` | #115, #116, #164 | 완료 (커밋 대기) |
| **완료** | T2. 거래내역 — `#164`에 T1과 함께 포함됨(사용자 결정, 2026-09-10) | 보유 자산 상세 패널의 "전체 거래내역" 탭. 검색/구분필터/페이지네이션까지 포함. 장마감결과는 이번 스코프 아님 | `feature/front/S15P21A401-164-assets-layout` | #117, #118, #164 | 완료 (커밋 대기, 장마감결과 제외) |
| **완료** | T3. 일별 손익 캘린더 | 커스텀 캘린더 그리드 (라이브러리 없음), 날짜 클릭 시 그날 거래내역/손익 표시 | `feature/front/S15P21A401-165-daily-pnl-calendar` | #133, #165 | 완료 (dev에 머지됨) |

## Phase 0.5 — P0 완료 후 실 API 연동 (2026-09-14 추가)
| Task | 내용 | 브랜치 | Jira | 상태 |
|---|---|---|---|---|
| 종목/차트/매수매도/보유자산 실 API 연동 | Phase1~3 mock을 백엔드 실 API + WebSocket(STOMP)으로 전면 교체, `code`→`stockId` 전환. Plan: `docs/plans/stock-api-integration-215.md` | `feature/front/S15P21A401-215-stock-api-integration` | #215 | 완료 (dev에 머지됨). 종목 상세/차트/실시간시세/매수매도는 게임 장 운영시간(09:00~18:00 KST) 제약으로 검증 일부 보류 |

---
### ⬆ P0/P1은 여기까지 (Phase 1~3). 아래 Phase 4~5는 P2 — 배포 이후 검토
---

## Phase 4 — 뉴스 (P2)
| Task | 내용 | 브랜치 | 커버 Story | 상태 |
|---|---|---|---|---|
| T1. 뉴스 목록 & 상세 | 리스트→상세 내비게이션. 실제로는 레퍼런스 이미지 확인 후 "게임 장(세션)별 AI 이슈 브리핑" 구조로 T3와 함께 통합 구현됨. Plan: `docs/plans/news-briefing-217.md` | `feature/front/S15P21A401-217-news-briefing` | #119, #120 | **완료** (구현/커밋 완료, MR 대기) |
| T2. 종목 연계 뉴스 | 종목 상세(Phase2 T1)에 임베드될 컴포넌트 | `feature/front/S15P21A401-121-stock-related-news` | #121 | 대기 |
| T3. 모닝/오후 브리핑 | T1(`#217`)의 "N번째 장 브리핑" 그리드로 통합 구현됨(원하는 장 선택 = 그 시점 브리핑 조회) | `feature/front/S15P21A401-217-news-briefing` | #122, #123 | **완료** (T1과 함께, MR 대기) |
| T4. 뉴스 이슈 북마크 (신규, `#217` 레퍼런스에서 발견) | 이슈 카드 북마크 추가/해제 + "북마크한 이슈" 섹션 | 미정 | 명시된 스토리 없음(추가 기능) | **1차 배포 범위 제외** (사용자 결정, 2026-09-14) — 배포 이후 별도 Task |

## Phase 5 — 랭킹 (P2)
| Task | 내용 | 브랜치 | 커버 Story | 상태 |
|---|---|---|---|---|
| T1. 랭킹목록 & 내순위 | 목록+하이라이트. Plan: `docs/plans/ranking-list-search-166.md` | `feature/front/S15P21A401-166-ranking-list` | #127, #128 | **완료** (mock, dev에 머지됨) |
| T2. 사용자 검색 랭킹조회 | 검색 인터랙션 별도 흐름 | `feature/front/S15P21A401-166-ranking-list` | #129 | **완료** (T1과 함께, mock) |
| T3. 순위변동그래프 & 게임순이익 | lightweight-charts 라인차트 재사용 | `feature/front/S15P21A401-166-ranking-list` | #132, #130 | **완료** (T1과 함께, mock) |
| 실 API 연동 (신규) | T1~T3 mock을 백엔드 실 API로 교체. Plan: `docs/plans/ranking-api-integration-216.md` | `feature/front/S15P21A401-216-ranking-api` | #215 연계 | **완료** (dev에 머지됨) |
| T4. 마이페이지 랭킹 위젯 | 기존 `ProfilePage.tsx`를 직접 수정하는 유일한 Task. 별도 브랜치로 격리 | `feature/front/S15P21A401-131-mypage-ranking-widget` | #131 | 대기 |

## Phase 6 — 챗봇 (P2, 담당 범위 2026-09-09 확정)
Figma 상 별도 라우트가 아니라 플로팅 버튼/오버레이 패널. `src/features/chatbot/`에 독립 폴더로 둔다 (다른 P2 Phase처럼 착수 시점에 폴더/컴포넌트 생성 — 지금은 미생성).
| Task | 내용 | 브랜치 | 커버 Story | 상태 |
|---|---|---|---|---|
| T1+T2. 챗봇 질의응답 UI + 답변 근거 표시 (Jira `#219`로 재발행, 2026-09-14) | 질문 입력 + 답변 표시(시장 시점 기준) + 답변 근거(출처) 확인을 한 Task로 진행 | `feature/front/S15P21A401-219-chatbot-ui` | #124, #125, #126 | 완료 |
| T3. 챗봇 API 연동 (Jira `#335`) | mock Q&A를 실제 STOMP(`SEND /app/chat`↔`SUBSCRIBE /user/queue/chat`) + REST(대화 목록/상세/삭제)로 교체 | `feature/front/S15P21A401-335-chatbot-api` | #124, #125, #126 | **구현 완료, 수동 검증 필요** — `docs/plans/chatbot-api-335.md` |

## 기존 코드 영향 지점
- `App.tsx`: 라우팅 확장 (Task 0에서 `/ranking`, `/news`, `/assets`, `/stock/list`, `/stock/list/:code` 추가)
- `shared/ui/Header.tsx`: Task 0에서 5탭 구조로 전면 변경 (게임/주식/뉴스/자산/랭킹, 3명 공용, 승인됨)
- `ProfilePage.tsx`: Phase5 T4에서만 수정 (유일한 지점, 별도 브랜치로 격리)

## 확인 필요 (미해결)
- `/api/v1/rankings`, `/api/v1/news` 엔드포인트가 API 명세서에 중복 등록되어 있음. BE 확인 필요
- 뉴스/AI 브리핑 API 스펙 미확정 → Phase4는 더미 데이터로 진행
- 챗봇 API(질의응답/근거) 스펙도 미확정으로 추정됨(백엔드에 AI 도메인 코드 자체가 아직 없음, 2026-09-09 확인) → Phase6도 더미 데이터로 진행 예정
- **종목 식별자 불일치 (2026-09-10 확인, `#164` 작업 중 발견)**: FE mock(`stockRanking.ts`/`mockStocks.ts`/`assets/api/holdings.ts`/`assets/api/transactions.ts` 등 stock 도메인 전체)은 종목을 문자열 `code`("AT" 등)로 식별하고 라우트도 `/stock/list/:code`. 반면 백엔드 `StockSummaryResponse`(`backend/.../stock/dto/StockSummaryResponse.java`)는 숫자 `stockId`(Long)로 식별, `logoUrl` 필드도 있음(현재 FE는 placeholder 원형 아이콘 사용 중). `Holding` 엔티티도 `(user_id, stock_id)` 복합키. 실 API 연동 시 `code`→`stockId`로 stock 도메인 전반(타입/라우트 파라미터/mock 키) 교체가 필요함 — 단순 함수 교체보다 범위가 큼. `Portfolio`/거래내역은 백엔드에 엔티티/컨트롤러 자체가 아직 없어 비교 대상 없음(완전 mock)
- **버그 리포트 (2026-09-10, `#165` 작업 중 발견, 코드 리뷰 결과) — 처리 전용 `fix` 브랜치에서 이어서 처리 예정**:
  1. ~~[치명적] `StockDetailPanel.tsx` 캔들스틱 차트가 안 뜸~~ → **해결됨**. 차트 생성 effect가 `[]` 의존성이라 `detail===null`인 첫 렌더(컨테이너 미존재) 때만 실행되고 끝나던 문제. `[detail !== null]`로 의존성 변경해서 데이터 로드 시점에 재실행되도록 수정, 종목 전환 시 재생성은 안 되게 boolean으로 처리(`StockDetailPanel.tsx:67`)
  2. [High] `OrderForm.tsx` — 종목(`code`) 전환 시 컴포넌트가 재사용되는데 `useState(currentPrice)`가 초기값만 반영해서 이전 종목의 가격/수량/탭 상태가 안 지워짐 (`OrderForm.tsx:16`, 부모에서 `key` 안 줌)
  3. [High] `OrderForm.tsx` — `handleSubmit`이 `quantity <= 0`만 검증. 가격을 스테퍼로 0원까지 내리거나, "최대" 수량 선택 후 가격을 올려 보유금액 초과해도 제출 막지 않음 (`OrderForm.tsx:22,36,69`)
  4. [Medium] `StockRankingPreview.tsx`(`/stock` 메인 "실시간 주목 종목") — Top5여야 하는데 `items.map()`으로 mock 전체(24개, `#154`에서 페이지네이션용으로 늘어남) 다 렌더링 (`StockRankingPreview.tsx:57`, `PROGRESS.md`엔 Top5로 명시돼 있음)
  5. [Medium] 대부분의 mock API 호출이 `.then()`만 있고 `.catch()` 없음(이번 세션에 새로 만든 `dailyPnl.ts`/`transactions.ts` 호출부도 동일). 실 API 전환 시 실패 처리 필요. 존재하지 않는 종목 코드 진입 시 상세 영역이 안내 문구 없이 그냥 빈 화면
  6. [구조] `stock`↔`assets` 폴더가 서로를 import(`stock`은 `assets/api/holdings·portfolio`, `assets`는 `stock`의 `StockBanner`·`MarketStatusMini`) — `#164`에서 의도적으로 결정한 방향이지만, `STRUCTURE.md`의 "독립적 유지" 원칙과 어긋나는 양방향 의존이라 커질수록 결합도 부담. 필요하면 market/portfolio를 `shared/` 또는 별도 도메인 계층으로 분리 검토

## 해결됨
- ~~챗봇(#124~126) 담당 범위 여부~~ → 2026-09-09, 이 사용자 담당으로 확정 (Phase 6)

## Phase 7 — 1차 배포 후 피드백 백로그 (2026-09-17 수집, P2/P3 — 아직 Jira 이슈화 안 됨)
1차 배포(2026-09-14) 이후 사용자 피드백 검토로 나온 개선 목록. 아직 우선순위/일정 확정 전이라 착수 순서는 유동적이며, 착수하는 Task부터 `docs/plans/`에 개별 Plan을 작성한다. Jira 이슈는 착수 시점에 생성.

### 실행 순서 제안 (2026-09-17)
FE 단독으로 끝낼 수 있는지, 이미 필요한 백엔드 필드가 있는지(코드로 확인함) 기준으로 정렬. 번호(`<번호>`)는 착수 시 Jira 이슈 생성 후 채운다.

| 순서 | Task | Jira 이슈 제목(안) | 브랜치명 | 비고 |
|---|---|---|---|---|
| 1 | WS 재연결 churn 수정 | `S15P21A401-292` | `fix/front/S15P21A401-292-ws-reconnect-churn` | **완료 (dev에 머지됨)** — `docs/plans/ws-reconnect-churn-292.md`. 원인 분석은 `docs/TROUBLESHOOTING.md` 참고 |
| 2 | 매도 시 평단가·실현손익 안내 | `S15P21A401-293` | `feature/front/S15P21A401-293-sell-realized-pnl` | **구현 완료, 수동 검증 필요** — `docs/plans/sell-realized-pnl-293.md`. `/stock/list` "보유 종목" 탭 컬럼도 함께 개편(거래량→평단가/평가손익/평가금액/수익률) |
| 3 | ~~종목 연계 뉴스~~ → 보류 | 기존 Jira `#121` | `feature/front/S15P21A401-121-stock-related-news` | **백엔드 협업 필요(2026-09-17 확인)** — `NewsIssue` 엔티티에 `stockId` 등 종목 연결 필드가 아예 없음(`category`/`keywords`/`title`뿐). 뉴스-종목 연결 필드를 백엔드에 먼저 요청해야 함. 순서를 뒤로 미룸 |
| 4 | 종목 상세 차트 실시간 시세 틱 반영 | `S15P21A401-297` | `feature/front/S15P21A401-297-chart-tick-graph` | **구현 완료, 수동 검증 필요** — `docs/plans/chart-live-tick-297.md`. 15초 폴링만 하던 차트를 1초 WS 틱으로 증분 갱신(`series.update()`)하도록 변경 |
| 5 | ~~마이페이지 랭킹 위젯~~ → 안 함 | 기존 Jira `#131` | — | **취소(2026-09-17, 사용자 결정)** — 더 이상 필요 없다고 확인. 착수 안 함 |
| 6 | ~~수익률 랭킹 1분 단위 갱신~~ → `#300`에 통합 완료 | `S15P21A401-300` | `feature/front/S15P21A401-300-ranking-realtime` | **구현 완료, 수동 검증 필요** — `docs/plans/ranking-realtime-300.md`. 백엔드에 이미 있던 실시간 WS 채널(`/topic/rankings/return-rate`, 장중 1분 주기) 구독으로 해결 |
| 7 | ~~무거래 유저 랭킹 제외~~ → `#300`에 통합 완료 | `S15P21A401-300` | `feature/front/S15P21A401-300-ranking-realtime` | **구현 완료, 수동 검증 필요** — 백엔드 필드 없이 `profit === 0`을 미거래 근사치로 간주해 FE에서 필터(2026-09-17, 사용자가 이 근사치로 진행하도록 재확인) |
| (순서 밖, 사용자 요청으로 먼저 진행) | 주식 도메인 다크 모드 | `S15P21A401-262` | `feature/front/S15P21A401-262-darkmode` | **구현 완료, 수동 검증 필요** — `docs/plans/stock-dark-mode-262.md`. 토글은 홈 화면 것 재사용, 새로 안 만듦 |
| 8+ | 나머지(AI 이유 안내, 뉴스-주가 연관성, 뉴스 미니게임, 모의투자 UI 리디자인/튜토리얼/단타방지) | — | — | 백엔드 AI 도메인 신설이 선행돼야 하거나(하락 이유 AI, 뉴스 연관성) 디자인 논의가 필요한 큰 작업. 위 1~7 끝난 뒤 재우선순위 결정 |

### 주식
| Task | 내용 | 상태 |
|---|---|---|
| 시세 움직임 자연스럽게 | 틱 이동 끊김 개선, 애니메이션/보간, 시가·종가 봉차트 표시, 상승/하락 흐름 가독성 개선 | 대기 |
| **장 오픈 시 실시간 시장 브리핑 알림** | 새 장(세션)이 열리면 브리핑 내용을 담은 모달을 띄우고, "읽음" 처리해야만 닫히게 강제. 기존 `MarketBriefingCard`는 `/stock` 화면에 있을 때만 조용히 갱신되어 눈에 안 띄는 문제 해결 | **구현 완료, 수동 검증 필요** — `docs/plans/market-open-briefing-alert.md` |
| 보유 종목 하락/상승 이유 AI 안내 | "내 주식이 왜 떨어졌는지" AI로 설명(뉴스를 안 읽는 문제의 대안) | 대기 |
| 모의투자 UI 오락성 리디자인 | | 대기 |
| 모의투자 튜토리얼 | 서버시간/흐름/수수료/즐기는 법 안내 | 대기 |
| 단타 방지 | 시간 제한 또는 매수금액 5% 수수료 | 대기 |
| 매도 시 손익 안내 | 평단가, 실현손익 표시 | 대기 |
| 다크 모드 | | **구현 완료, 수동 검증 필요** (`#262`, `docs/plans/stock-dark-mode-262.md`) |
| **예약(지정가) 매수/매도 주문 접수** | 기존 시장가 전용 `OrderForm`에 지정가 옵션 추가. 목록 조회·취소는 후속 Task로 분리 | **구현 완료, 수동 검증 필요** (`#327`, `docs/plans/limit-order-327.md`, dev에 머지됨). next_task: `#330`(미체결 예약 목록) → `#329`(예약 취소). 지정가 주문이 실제 체결될 때 토스트 알림이 안 오는 건 확인된 설계상 갭 — `#330`에서 함께 처리하기로 결정(2026-09-22) |
| **내 미체결 예약 주문 목록** | `StockListTable` 3번째 탭("미체결")에서 `GET /pending` 조회 결과 표시. 취소 버튼은 `#329` 스코프 | **구현 완료, 수동 검증 필요** (`#330`, `docs/plans/pending-order-list-330.md`, dev에 머지됨). 확인된 갭(신규 접수 시 탭 열어둬도 즉시 반영 안 됨)은 FE 우회 대신 **백엔드에 `placeOrder()` portfolio push 추가 요청**으로 해결하기로 결정(2026-09-22, 요청 발송·반영 대기 중) |
| **예약 주문 취소** | "미체결" 탭에 취소 버튼 + 커스텀 확인 모달(`CancelOrderConfirmModal`) 추가, `DELETE /api/v1/orders/{orderId}` 연동 | **구현 완료, 수동 검증 필요** (`#329`, `docs/plans/pending-order-cancel-329.md`). 예약 매수/매도 관련 Task(`#327`→`#330`→`#329`) 전부 완료 |

### 랭킹
| Task | 내용 | 상태 |
|---|---|---|
| 무거래 유저 랭킹 제외 | 거래내역 없음(0원)인 사용자 랭킹에서 제외 | **구현 완료, 수동 검증 필요** (`#300`, `docs/plans/ranking-realtime-300.md`) |
| 수익률 랭킹 1분 단위 실시간 갱신 | 갱신 주기 명시 안내 문구 포함 | **구현 완료, 수동 검증 필요** (`#300`, `docs/plans/ranking-realtime-300.md`) |

### 뉴스
| Task | 내용 | 상태 |
|---|---|---|
| 뉴스 오락화(미니게임) | 예: "ㅇㅇ반도체 주가 오른다/내린다" 예측형 미니게임 | 대기 |
| 뉴스 원문 날짜 처리 방침 | 원문 데이터 날짜 표시 여부/방식 결정 | 대기 |
| 기업별 관련 뉴스 | 종목별 관련 뉴스 수집(Phase4 T2 `#121`과 연계) | 대기 |
| 보유 종목 등락 이유 뉴스 제공 | 위 "보유 종목 AI 안내"와 데이터 소스 공유 가능 | 대기 |
| 뉴스-주가 연관성 가시화 | 뉴스에 관련 종목 표시, 호재/악재·예상영향 안내, 뉴스 공개시점과 주가 움직임 연결 | 대기 |
