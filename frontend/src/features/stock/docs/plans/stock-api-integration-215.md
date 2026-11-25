# Plan — 종목/차트/매수매도/보유자산 실 API 연동 (S15P21A401-215)

브랜치: `feature/front/S15P21A401-215-stock-api-integration`
Jira: `S15P21A401-215` "[FE] 종목/차트/매수매도/보유자산 실 API 연동 구현", Epic #12 투자.

참고: 2026-09-13 세션에서 백엔드 코드를 직접 확인함. `stock`/`order`/`domain/portfolio`/`domain/ranking` 도메인 모두 컨트롤러+서비스+테스트까지 구현돼 있었음(뉴스/AI/챗봇 도메인은 여전히 없음 — Phase4/6은 계속 mock 유지). 다만 FE mock은 종목을 문자열 `code`로 식별하는데 백엔드는 숫자 `stockId`를 씀 — `PHASE.md`에 이미 기록된 미해결 이슈이고, 이번 Task에서 반드시 먼저 해결해야 함.

## 목표
mock 기반 `stock`/`assets` 도메인 전체를 백엔드 실 API + WebSocket(STOMP)으로 교체.
- 종목 목록/상세/차트: `GET /api/v1/stocks`, `/api/v1/stocks/{stockId}`, `/api/v1/stocks/{stockId}/chart`
- 실시간 시세: STOMP `/topic/stocks/prices` 구독
- 매수/매도 주문: `POST /api/v1/orders`(접수 응답) + STOMP `/user/queue/orders`(체결 결과, 비동기)
- 보유자산/거래내역/손익캘린더: `GET /api/v1/portfolio/holdings`, `/transactions`, `/calendar`
- 종목 식별자를 문자열 `code` → 숫자 `stockId`로 전면 전환 (라우트 파라미터 포함)

## 배경 조사 (이번 세션에서 확인한 것)
- 응답 포맷은 `ApiResponse<T>` → `{ statusCode, message, data }`. FE `auth/authApi.ts`에 이미 같은 포맷을 다루는 `ApiEnvelope<T>`/`ApiError`/`Authorization: Bearer` 패턴이 있어 이번에 stock 도메인 공용 wrapper로 일반화
- 인증: 컨트롤러가 `@CurrentUserId` 사용 → 요청에 `Authorization: Bearer <accessToken>` 필요. 토큰은 `auth/authStorage.ts`의 `getAuthSession()`으로 조회
- dev 프록시: `vite/config.dev.mjs`에 `/api` → `localhost:8080`만 있고 **WebSocket(`/ws`) 프록시가 없음** — 추가 필요
- CLAUDE.md 기술스택에 `@tanstack/react-query`, `@stomp/stompjs`가 이미 "사전 승인" 목록에 있지만 실제로 설치/사용된 적은 없음 — 이번이 최초 도입
- 종목 식별자 불일치: 백엔드 `StockSummaryResponse.stockId`(Long), FE는 `code`(string) 전역 사용 — 목록/상세/차트/보유종목/거래내역/라우트(`/stock/list/:code`) 전부 영향
- 백엔드에 `domain/ranking/controller/RankingController.java`도 이미 존재함 확인 (이번 스코프엔 미포함, "안 할 일" 참고)
- 백엔드 로컬 기동 방법(DB 필요 여부, application.yml 위치 등)은 리포에서 못 찾음 — 시작 전 백엔드 담당자에게 확인 필요

## 수정/신규 파일

### 공용 인프라 (신규)
- `stock/api/httpClient.ts` — fetch wrapper: `API_BASE_URL`, `ApiEnvelope<T>`, `ApiError`, `Authorization` 헤더 자동 부착, 401 시 `refreshAccessToken()` 1회 재시도
- `stock/api/socketClient.ts` — `@stomp/stompjs` 클라이언트 싱글턴, 연결/재연결/구독 헬퍼
- `@tanstack/react-query` 설치, `app/App.tsx`에 `QueryClientProvider` 추가 (**공용 파일, 승인 필요 항목으로 별도 표시**)
- `vite/config.dev.mjs` — `/ws` 프록시 추가 (`ws: true`) (**공용 설정 파일, 승인 필요**)

### 종목 목록/상세/차트 (`stock/`)
- `stock/api/mockStocks.ts` 삭제 → `stock/api/stocks.ts` 신규 (`useStocks()`, `code: string` → `stockId: number` 전환)
- `stock/api/stockDetail.ts` → 실 API로 교체 (`getStockDetail(stockId)`, `getChart(stockId, period, interval)`), mock 분봉/일봉 생성 로직 제거
- `stock/components/StockListTable.tsx`, `StockDetailPanel.tsx`, `stock/pages/StockListPage.tsx` — `code` prop/상태를 `stockId`(number)로 전환, react-query `useQuery` 사용
- `stock/components/StockRankingPreview.tsx` — 목록 API 재사용, `code`→`stockId` 링크 전환
- `app/App.tsx` 라우트 `/stock/list/:code` → `/stock/list/:stockId` (**공용 파일, 승인 필요**)

### 실시간 시세
- `StockDetailPanel.tsx`/`StockListTable.tsx`에서 `socketClient` 구독 → `queryClient.setQueryData`로 현재가 갱신 (CLAUDE.md에 명시된 패턴 그대로)

### 매수/매도 (`stock/components/OrderForm.tsx`)
- `stock/api/orders.ts` 신규 — `placeOrder(stockId, side, quantity)` (`POST /api/v1/orders`)
- 주문 접수 후 `/user/queue/orders` 구독해서 체결 결과 수신 시 보유자산 캐시(react-query) invalidate, `OrderForm`에 결과 메시지 표시
- 기존 "mock 확인 메시지만 표시" 로직 제거

### 보유자산/거래내역/캘린더 (`assets/`)
- `assets/api/holdings.ts`, `transactions.ts`, `dailyPnl.ts` → 각각 `GET /api/v1/portfolio/holdings`, `/transactions`(date/page/size), `/calendar`(month)로 교체
- `assets/api/portfolio.ts` — 자산 요약(총자산/손익/수익률)은 holdings 응답에서 파생 (백엔드에 별도 요약 엔드포인트 없으면 FE에서 합산 계산)
- `HoldingSummaryCard`, `AssetSummaryCard`, 거래내역 탭, 캘린더 컴포넌트는 필드명만 API 응답에 맞게 조정, UI 구조는 유지

## 이유
- 배포가 내일(2026-09-14)이라 실 데이터로 핵심 매매 흐름이 동작하는 게 가장 중요 (P0 완성도)
- `stockId` 전환을 미루면 매수/매도·보유자산 연동 단계에서 다시 부딪히므로 목록/상세 단계에서 한 번에 처리
- react-query+STOMP는 CLAUDE.md에 이미 정해둔 패턴이라 새 기술 결정 없이 바로 적용 가능

## 안 할 일
- 뉴스/AI 브리핑/챗봇 API 연동 — 백엔드 도메인 자체가 없음 (계속 mock)
- 랭킹 API 연동 — 백엔드에 `RankingController` 존재는 확인했지만 이번 스코프엔 포함 안 함 (`#166` 브랜치는 이미 MR 초안까지 나간 상태라 건드리지 않음, 필요하면 별도 후속 Task)
- 인증/토큰 갱신 로직 자체 개선 — 기존 `authApi.ts`의 `refreshAccessToken()` 그대로 재사용
- 주문 실패/거부 시나리오의 세밀한 에러 UX — 일단 에러 메시지 표시 수준까지만, 폴리싱은 다음 패스

## 구현 중 확인된 차이 (계획 대비)
- **현금 잔액(Wallet) 조회 API가 없음**: `Wallet` 엔티티는 있지만 이를 내려주는 REST 엔드포인트가 없어(`UserController`/`PortfolioController` 어디에도 없음), "투자 가능 금액"을 화면에 보여줄 방법이 없다. 사용자 확인 후 이번 Task는 이 값 없이 진행하기로 함:
  - `OrderForm`: 매수 시 "최대 수량" 버튼 제거(계산 불가), 매도는 보유수량 기준 유지. 잔액 부족은 서버가 주문 체결 단계에서 `INSUFFICIENT_BALANCE`로 거부하면 그 메시지를 그대로 보여주는 방식으로 처리
  - `assets/api/portfolio.ts`의 `PortfolioSummary`는 보유 종목 평가금액 기준으로만 계산(현금 미포함). "총자산"이라는 표현 대신 "총 평가금액"으로 라벨 변경 (`AssetSummaryCard`/`AssetsSummaryCard`)
  - 나중에 백엔드에 잔액 API가 추가되면 이 부분들을 되돌리고 실제 총자산/투자가능금액을 복원해야 함
- **주문은 지정가가 아니라 시장가만 지원**: `OrderCreateRequest`에 가격 필드가 없음(`orderId`/`stockId`/`side`/`quantity`만). 기존 mock `OrderForm`의 "주문 가격" 스테퍼(지정가 입력 UX)는 제거하고 현재가를 참고용으로만 표시하도록 변경
- **일별 손익 캘린더에 수익률 없음**: `CalendarResponse.DailyPnlResponse`는 `dailyPnl`(금액)만 제공하고 비율은 없어서, `DailyRecordPanel`의 "일 수익률" 통계는 제거함 (금액만 표시)
- **거래내역에 게임 보상(`GAME_REWARD`)이 섞여 내려옴**: mock엔 없던 유형이라 `TransactionsTable`/`DailyRecordPanel`에 필터 옵션과 표시 분기를 추가함
- **종목 목록 정렬 API 없음**: `GET /api/v1/stocks`에 정렬 파라미터가 없어(scope/keyword/page/size만) 기존처럼 한 번에 최대치(size=100)를 가져와 프론트에서 거래량/등락률로 정렬 — 종목이 100개를 넘으면 정렬이 부정확해질 수 있음(현재는 발생 가능성 낮다고 판단, 필요 시 백엔드에 정렬 파라미터 추가 요청)

## 테스트 방법
- 백엔드 로컬 기동 확인 (`./gradlew bootRun` 등, DB 등 필요 여부는 백엔드 담당자에게 확인)
- `pnpm check` 통과
- `pnpm dev-nolog`: `/stock/list` 목록→상세→차트(기간/간격 전환)→매수/매도 제출→체결 결과 반영→`/assets` 보유자산/거래내역/캘린더에 실제 반영되는지 확인
- 실시간 시세: 종목 상세를 열어둔 채로 시세가 갱신되는지 확인
- 회귀: `/stock` 메인 위젯(`StockRankingPreview`, `AssetSummaryCard`), `InvestmentRankingPreview`(`#166`에서 옮긴 것) 정상 동작

## 상태
```
implementation: complete
verification: not-run
commit: pending
next_task: 백엔드 로컬 기동(DB_URL/JWT_SECRET 등 .env 필요) 후 pnpm dev-nolog로 목록→상세→매수매도→보유자산 수동 확인
```

`pnpm lint`/`pnpm typecheck`/`pnpm build-nolog` 모두 통과(typecheck의 `GameScene.ts` 에러 4건은 이번 변경과 무관한 기존 실패, 세션 시작 시 베이스라인으로 이미 확인함). 백엔드가 DB 접속정보 등을 요구하는 `.env`가 이 환경에 없어(`backend/.env`, gitignore 대상) 로컬에서 직접 기동해 브라우저로 확인하지 못했다 — 사용자가 로컬 백엔드를 띄운 뒤 위 next_task를 진행해야 한다.
