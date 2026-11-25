# Plan — 미체결 종목 호출/매수 가능 자산 수정 검증 + 예약 주문 체결·거부 토스트 (S15P21A401-337)

브랜치: `fix/front/S15P21A401-pending-order-available-cash`
Jira: `S15P21A401-337` "미체결 종목 호출 수정 및 매수 가능한 자산 데이터 수정"
관련: `#327`→`#330`→`#329`(예약 매수/매도 흐름). `docs/plans/pending-order-list-330.md`에 "지정가 체결 시 토스트 알림 없음"이 확인된 갭으로 기록되어 있고, `PHASE.md`에 "`#330`에서 함께 처리하기로 결정"이라 적혀 있음 — 이번 브랜치에서 그 갭을 마저 처리한다.
참고: [[project-pending-order-list-330-status]], [[project-reserved-order-327-api]] 메모리.

## 배경 — 이번 브랜치가 다루는 두 가지

### (A) 백엔드 버그 2건 수정 확인 (FE 코드 변경 없음)
1. `OrderController.placeOrder()` — 지정가 주문이 `PENDING`으로 접수될 때 `/user/queue/portfolio` push가 없어서 "미체결" 탭과 "주문 가능 자산"이 새 예약을 즉시 반영 못 하던 문제. 백엔드 코드 확인 결과 `portfolioRealtimePublisher.publish(userId)` 호출이 `PENDING` 분기에 추가되어 있음(수정 완료).
2. `PortfolioSummaryService.getSummary()` — `availableCash`가 `Wallet.getBalance()`(예약 잠금분 포함 총잔액)를 쓰고 있어서 지정가 예약이 잠근 금액이 "주문 가능 자산"에 반영 안 되던 문제. 백엔드 코드 확인 결과 `Wallet.availableBalance()`(예약분 차감)로 수정됨. 덤으로 `totalAsset`은 총잔액(`balance`) 기준을 유지하도록 조정되어 있어 예약 여부와 무관하게 총자산이 안정적임.
3. FE는 이미 두 값 모두 `subscribePortfolioUpdates()`로 트리거만 받고 재조회하는 구조(`useAssetSummary.ts`, `StockListTable.tsx:169`의 `loadPending`)라서, 백엔드 수정만으로 FE가 추가 코드 없이 정상 동작해야 한다. **이 부분은 코드 변경 없이 브라우저 수동 검증만 한다.**

### (B) 예약(지정가) 주문이 나중에 체결/거부될 때 토스트 추가 (신규 구현)
- 현재 `OrderForm.tsx`는 지정가 주문이 `PENDING`으로 접수되면 "예약 주문이 접수됐어요" 토스트만 띄우고, `pendingOrderId`를 설정하지 않는다(즉시 체결 흐름과 분기됨) → 그 주문이 나중에 실제로 체결/거부될 때(`/user/queue/orders`로 옴) 알려줄 방법이 없다.
- `OrderForm`은 특정 종목 상세 화면에 마운트되는 컴포넌트라, 예약이 실제로 체결되는 시점엔 사용자가 그 화면을 떠나 있을 가능성이 높다(다른 종목 보는 중, 자산/랭킹/게임 화면 등) → 컴포넌트 로컬 리스너로는 근본적으로 못 잡는다. 앱 전역에서 항상 켜져 있는 리스너가 필요하다.

## 목표
예약(지정가) 매수/매도 주문이 나중에 체결(FILLED)되거나 거부(REJECTED)되면, 어느 화면에 있든 토스트로 알려준다.

## 설계

### 문제: 이벤트만으로는 "즉시체결 주문"과 "예약 주문"을 구분 못함
`OrderResultEvent`(`/user/queue/orders`)엔 주문 유형 정보가 없다(`orderId, stockId, side, quantity, status, executedPrice?, executedAt?, reason?`뿐). 전역 리스너가 모든 FILLED/REJECTED에 토스트를 띄우면, 시장가 즉시체결 시 `OrderForm`의 기존 로컬 토스트와 **중복 토스트**가 뜬다(폼이 마운트된 상태로 주문을 넣는 게 일반적인 경로이므로 이게 메인 케이스가 깨지면 안 됨).

### 해결: `orders.ts`에 "추적 중인 예약 주문 ID" 모듈 상태 추가
- `placeOrder()`가 `status: "PENDING"`을 반환할 때 그 `orderId`를 내부 `Set`에 등록한다.
- `getPendingOrders()` 조회 결과에 포함된 모든 `orderId`도 등록한다(새로고침 후에도 이미 떠 있던 예약을 계속 추적하기 위함).
- `cancelOrder()`가 호출되면 해당 `orderId`를 추적 목록에서 제거한다(취소된 주문은 나중에 체결/거부 이벤트가 안 오지만, 방어적으로 제거).
- 신규 함수 `consumeTrackedPendingOrder(orderId): boolean` — 추적 목록에 있으면 제거하고 `true`, 없으면 `false` 반환. 전역 리스너가 이걸로 "이 이벤트가 예약 주문 건인지"를 판별한다.
- 즉시체결(시장가) 주문 `orderId`는 애초에 이 Set에 안 들어가므로, 전역 리스너가 자동으로 걸러진다 — `OrderForm` 쪽 코드는 손댈 필요 없음(기존 로컬 처리 그대로 유지).

### 전역 리스너: 신규 컴포넌트 `PendingOrderFillNotifier`
- `stock/components/PendingOrderFillNotifier.tsx` 신규. UI 없음(`return null`), `subscribeOrderResults()` 구독만 하는 컴포넌트.
- 마운트 시 `getPendingOrders()`를 한 번 호출해 기존 추적 목록을 시딩(로그인 직후/새로고침 직후에도 이미 떠 있는 예약을 놓치지 않기 위함 — 부수효과로 `orders.ts`의 Set을 채움).
- 이벤트 수신 시 `consumeTrackedPendingOrder(event.orderId)`가 `false`면 무시(즉시체결 건).
- `true`면: `getStockDetail(event.stockId)`로 종목명 조회(실패 시 "종목") → `FILLED`면 성공 토스트("OO주를 MM원에 매수/매도 예약이 체결됐어요"), `REJECTED`면 실패 토스트(사유 메시지, `OrderForm`과 같은 `ORDER_REJECT_MESSAGES`를 `orders.ts`로 옮겨 공유).
- `App.tsx`의 `ServiceLayout`에 조건 없이(전체화면 라우트 포함) 마운트 — 로그인 세션 동안 항상 살아있어야 하므로.

## 수정 파일
1. **`stock/api/orders.ts`**
   - `ORDER_REJECT_MESSAGES` export (기존 `OrderForm.tsx`의 `REJECT_MESSAGES`를 이곳으로 이동, `OrderForm.tsx`는 import로 교체)
   - 모듈 레벨 `trackedPendingOrderIds: Set<string>` + `placeOrder`/`getPendingOrders`/`cancelOrder`에 등록·해제 로직 추가
   - `consumeTrackedPendingOrder(orderId: string): boolean` 신규 export
2. **`stock/components/OrderForm.tsx`**
   - 로컬 `REJECT_MESSAGES` 상수 제거, `orders.ts`의 `ORDER_REJECT_MESSAGES` import로 교체(동작 변경 없음)
3. **`stock/components/PendingOrderFillNotifier.tsx`** (+ 필요 시 최소 `.css`, 렌더 없으므로 아마 불필요) 신규
4. **`app/App.tsx`**
   - `ServiceLayout`에 `<PendingOrderFillNotifier />` 추가(전체화면 라우트 여부와 무관하게 항상 렌더)

## 이유
- `orders.ts`에 추적 상태를 두는 이유: 이미 `placeOrder`/`getPendingOrders`/`cancelOrder`가 예약 주문의 생명주기를 아는 유일한 곳이라, 여기서 관리하는 게 새로운 전역 스토어(Zustand 등)를 도입하는 것보다 단순함
- `getStockDetail` 단건 조회로 종목명을 얻는 이유: 전역 리스너는 특정 종목 목록을 들고 있지 않고, `getStocks()`(최대 100개)를 매번 새로 받는 것보다 필요한 1건만 조회하는 게 가볍다
- `App.tsx`(공용 파일) 수정이 필요한 이유: 이 리스너는 특정 stock 하위 라우트가 아니라 로그인 세션 전체에서 항상 켜져 있어야 하는데, 그런 최상위 마운트 지점이 `App.tsx`뿐이다(사전 승인 필요 — Plan 승인 시 함께 확인)

## 안 할 일
- 즉시체결(시장가) 주문의 토스트 로직 변경 — 기존 `OrderForm.tsx` 로컬 처리 그대로 유지
- 취소로 인한 알림 — 취소는 사용자가 그 자리에서 직접 누른 동작이라 이미 즉시 토스트가 있음(`StockListTable.tsx`), 이번 스코프 아님
- 만료(`expiresAt` 경과)로 인한 알림 — 백엔드에 개별 알림 이벤트가 없음(`project-reserved-order-327-api` 메모리 참고), 이번 스코프 아님

## 테스트 방법
- `pnpm check`
- (A) 지정가 매수 예약 접수 → "미체결" 탭 + "주문 가능 자산"이 새로고침 없이 즉시 반영되는지, 취소 시 원복되는지
- (B) 지정가 예약 접수 후 **다른 화면(자산/랭킹/게임 등)으로 이동** → 지정가 도달로 체결 → 이동해 있던 화면에서 토스트가 뜨는지
- (B) 시장가 매수/매도 시 기존 토스트가 중복 없이 그대로 뜨는지(회귀 확인 — 가장 중요)
- (B) 예약 주문이 거부(REJECTED)되는 케이스 재현 가능하면 확인, 어려우면 코드 리뷰로 갈음
- 새로고침 직후(이미 떠 있던 예약이 있는 상태) 체결되어도 토스트가 뜨는지(`getPendingOrders` 시딩 확인)

## 상태
```
implementation: in-progress
verification: not-run
commit: pending
next_task: 없음 (예약 매수/매도 흐름 `#327`→`#330`→`#329`→`#337` 전부 완료 예정)
```
