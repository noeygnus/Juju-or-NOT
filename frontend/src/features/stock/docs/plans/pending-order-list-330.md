# Plan — 내 미체결 예약 주문 목록 (S15P21A401-330)

브랜치: `feature/front/S15P21A401-330-pending-order-list`
Jira: `S15P21A401-330` "[FE] 내 미체결 예약 목록" (추정 — 사용자 결정으로 `#327`에서 분리)
관련: `#327`(접수, 완료·머지됨) → `#330`(이번) → `#329`(취소, 다음 브랜치). 순서는 `docs/plans/limit-order-327.md`에 기록됨.
참고: [[project-reserved-order-327-api]] 메모리 — 취소/만료는 `/queue/orders`로 안 오고 `/queue/portfolio` push만 옴(만료는 개별 알림 없음).

## 목표
`StockListTable`에 "미체결" 3번째 탭을 추가해서, `GET /api/v1/orders/pending`으로 내 예약(PENDING) 주문 목록을 보여준다. 취소 버튼은 이번 스코프 아님(`#329`).

## 배경 조사 (백엔드 코드 직접 확인, `~/Downloads/limit-order-api.md` 대신 소스로 검증)
- `OrderController.pendingOrders()` — `GET /api/v1/orders/pending`, 인증 유저 기준 최신순, 응답 `List<PendingOrderResponse>`
- `PendingOrderResponse` 필드: `orderId, stockId, side(BUY/SELL), orderType, quantity, limitPrice, expiresAt(Instant), createdAt(Instant)` — **`stockName` 없음**, `stockId`만 옴 → 종목명은 `StockListTable`이 이미 갖고 있는 `allItems`(`getStocks()`)에서 조인해야 함(기존 "보유 종목" 탭이 `holdingsById` + `allItems`로 조인하는 것과 동일 패턴)
- `orderType`은 이 엔드포인트에서 항상 `"LIMIT"`이다(시장가는 즉시 `ACCEPTED`라 PENDING으로 안 남음) → 화면에 `orderType` 컬럼은 굳이 안 둠(항상 같은 값)
- **갱신 트리거 재검증(중요, 기존 계획 문서와 실제 코드가 다름)**: `#327` Plan/PROGRESS엔 "지정가 접수 시 `/queue/portfolio` push"라고 적혀있었는데, 실제 `OrderService.placeOrder()`엔 그 publish 호출이 없음(`OrderController`/`OrderSettlementListener`/`LimitOrderExpiryScheduler`/`LimitOrderMatcher`에만 있음, 즉 **취소·체결·만료** 시점에만 push). **새 예약 접수 자체는 어떤 WS 이벤트도 안 옴.**
  - 체결(FILLED): `subscribeOrderResults` 이벤트로 해당 주문이 목록에서 빠져야 함 → 이 이벤트를 트리거로 재조회
  - 취소(`#329`, 이번 스코프 아니지만 남이 다른 탭에서 취소할 수도 있음)·만료: `subscribePortfolioUpdates` push를 트리거로 재조회(만료는 60초 주기 sweeper + 개별 알림 없음, `LimitOrderExpiryScheduler.java` 확인)
  - **신규 접수**: 아무 이벤트도 안 오므로, 탭이 이미 "미체결"로 열려 있는 상태에서 사용자가 우측 `OrderForm`으로 새 예약을 넣으면 좌측 목록이 즉시 반영 안 됨. 탭을 한번 벗어났다 들어오면(재마운트/재조회) 반영됨
    - 처리 방법 3안: (A) 무시하고 탭 재진입 시에만 최신화(추가 코드 없음), (B) "미체결" 탭이 활성일 때만 짧은 주기(예: 15~20초) polling 추가, (C) `OrderForm`에 콜백을 추가해 부모(`StockListPage`)를 거쳐 강제로 알려줌(컴포넌트 간 prop 연결 신설, 기존에 없던 결합)
    - **(B) 추천**: 기존 "보유 종목" 탭도 REST 우선 + WS 트리거 보완 패턴이고, 랭킹 쪽에 이미 폴백 polling(`scheduleHourlyRefresh`) 선례가 있음. (C)는 남매 컴포넌트 간 새 결합을 만들어야 해서 부담이 크고, 이 Task 범위(목록 "조회")를 넘어서는 리팩토링으로 보임
    - **사용자 결정(2026-09-22, 1차)**: 이번엔 **(A)로 진행** — 목록 화면부터 먼저 만들고, 신규 접수 즉시반영 방식(폴링 vs prop 연결)은 화면이 나온 뒤에 다시 정하기로 함. 즉 이번 구현 범위엔 폴링 타이머를 넣지 않는다(아래 수정 파일 목록에서 폴링 관련 항목 제외)
    - **사용자 결정(2026-09-22, 2차, 최종)**: 폴링/prop 연결(FE 단독 우회) 대신 **백엔드에 요청**하는 쪽으로 확정 — `OrderService.placeOrder()`의 LIMIT 분기에도 취소/체결/만료와 동일하게 `portfolioRealtimePublisher.publish(userId)`를 추가해달라고 요청함(2026-09-22, 요청 발송 완료). 반영되면 FE는 이미 구독 중인 `subscribePortfolioUpdates()`로 신규 접수까지 추가 코드 없이 자동으로 처리됨. 백엔드 반영 전까지는 "탭 재진입 시에만 최신화"가 임시 동작

## 수정 파일
1. **`stock/api/orders.ts`**
   - `PendingOrder` 타입 + `getPendingOrders(): Promise<PendingOrder[]>` 신규 (`apiGet("/api/v1/orders/pending")`)
2. **`stock/components/StockListTable.tsx`** (+ `.css`)
   - `ListTab`에 `"pending"` 추가, 탭 버튼("미체결") 추가
   - `pendingOrders` state 추가, 컴포넌트 마운트 시 최초 조회 + `subscribeOrderResults`(FILLED 시 재조회) + `subscribePortfolioUpdates`(재조회) 구독은 항상 등록(다른 탭 보고 있어도 되게, 기존 "보유 종목" 구독과 동일 lifecycle)
   - 폴링/타 컴포넌트 연결은 이번엔 추가 안 함(위 배경조사 결정 참고) — "미체결" 탭을 열어둔 채 새 예약을 접수해도 즉시 반영은 안 됨, 탭 재진입 시 최신화. 이 갭 해결 방식은 화면 확인 후 별도로 결정
   - 컬럼: 종목명(`allItems` 조인) · 구분(매수/매도, `TransactionsTable`과 동일하게 매수→`is-up`, 매도→`is-down`) · 수량 · 지정가 · 접수일시(`createdAt`, `HH:mm`) · 마감(`expiresAt`, `HH:mm`)
   - 검색(`search`)은 기존처럼 종목명 기준으로 이 탭에도 적용. 정렬은 기존 컬럼 클릭 정렬 패턴 재사용(종목명/수량/지정가/접수일시), 기본 정렬은 백엔드가 이미 주는 최신순(`createdAt desc`) 유지
   - 빈 상태 문구: "미체결 예약 주문이 없어요."

## 이유
- `stockName` 조인을 `allItems`에서 하는 이유: 백엔드가 안 주고, 이미 로드된 종목 목록을 재사용하는 게 별도 API 호출보다 낫고 "보유 종목" 탭 선례와 일치
- `orderType` 컬럼을 안 두는 이유: `/pending`엔 항상 `LIMIT`만 오므로 정보값이 없음
- 신규 접수 즉시반영을 polling(B)으로 처리하는 이유: 백엔드에 이벤트가 없는 게 확인된 사실이라 프론트만으로 완벽 실시간은 불가능하고, 짧은 폴링이 가장 단순하고 기존 선례(`scheduleHourlyRefresh`)와 결이 맞음. 탭이 열려 있을 때만 돌려서 불필요한 요청은 최소화

## 안 할 일
- 취소 버튼/액션 — `#329` 브랜치
- 페이지네이션은 기존 10개/페이지 패턴 그대로 재사용(신규 로직 없음)
- **신규 예약 접수 시 "미체결" 탭 즉시 갱신을 FE 단독(폴링/prop 연결)으로 구현** — 백엔드 요청(`placeOrder()`에 portfolio push 추가)으로 해결하기로 최종 결정(2026-09-22), FE 추가 코드 불필요. 백엔드 반영 확인 후 이 항목은 자연히 해소됨(별도 확인 필요)

## 테스트 방법
- `pnpm check` (baseline 무관 에러 제외 신규 에러 없는지)
- 장중 지정가 매수/매도 예약 접수 → (같은 탭 안 보고 있다가) "미체결" 탭 클릭 시 새 예약이 보이는지
- "미체결" 탭을 이미 보고 있는 상태에서 새 예약 접수 → 폴링 주기(20초) 내에 반영되는지
- 지정가 시장가 도달로 체결(FILLED) → 목록에서 즉시 빠지는지(폴링 기다리지 않고)
- 만료 시각(18:00) 이후 → 다음 sweep(최대 60초) + 우리 쪽 portfolio push 트리거로 목록에서 빠지는지
- 미체결 예약이 없는 계정 → 빈 상태 문구 확인
- 종목명 검색 필터가 미체결 탭에도 정상 적용되는지

## 상태
```
implementation: complete
verification: eslint+tsc+build-nolog passed (baseline 6건 무관 에러 제외 신규 에러 없음), 브라우저 수동 확인 필요
commit: pending
next_task: S15P21A401-329 (예약 취소 기능) — 백엔드 portfolio push 요청 반영 확인 + 브라우저 수동 확인 후 착수
```
