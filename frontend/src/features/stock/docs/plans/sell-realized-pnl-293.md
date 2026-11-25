# Plan — 매도 시 평단가·실현손익 안내 (S15P21A401-293)

브랜치: `feature/front/S15P21A401-293-sell-realized-pnl`
Jira: `S15P21A401-293` "[FE] 매도 주문 시 평단가·실현손익 안내"

## 목표
백로그("매도할 때 평단가, 팔았을 때 얼마 벌고 얼마 잃는지 알려주기")에 대응한다. 두 지점에 반영한다:
1. `/stock/list`의 "보유 종목" 탭 — 지금은 "전체 종목" 탭과 컬럼이 완전히 같아서(현재가/등락률/거래량), 이미 보유한 종목을 볼 때 필요한 평단가·손익 정보가 없음
2. 매도 폼(`OrderForm`) — 평단가 표시 + 매도 체결 후 실현손익 안내

## 배경 조사
- **평단가는 이미 다 와있음, 백엔드 변경 불필요**:
  - `StockDetail.holding.averagePrice`(`stock/api/stockDetail.ts:5`) — `OrderForm`에 `holding` prop으로 이미 전달됨
  - `Holding.averagePrice`(`assets/api/holdings.ts:13`, `GET /api/v1/portfolio/holdings`) — `StockListTable`이 이미 `getHoldings()`로 불러오고 있음(지금은 `stockId`/`quantity`만 뽑아 씀)
- **체결 결과(`OrderResultEvent`, 백엔드 `order/dto/OrderResultEvent.java`)엔 손익 필드가 없음** — `executedPrice`/`quantity`/`status`만 옴. 실현손익은 프론트에서 `(executedPrice - averagePrice) * quantity`로 계산
- **두 "보유 종목" 뷰의 비일관성 발견**: `/assets`의 `HoldingsTable.tsx`는 이미 종목명/보유수량/평가손익/평가금액/현재가/수익률/매입금액/평균단가까지 다 보여주는데, `/stock/list`의 "보유 종목" 탭(`StockListTable.tsx`)은 "전체 종목" 탭과 같은 `<table>`을 그대로 재사용해서 보유수량만 조건부로 추가하고 나머지(현재가/등락률/거래량)는 동일함 — 보유 종목에서 굳이 필요 없는 거래량은 그대로 있고 평단가/손익은 없음
- **`StockListTable`은 이미 `/topic/stocks/prices`로 현재가를 실시간 갱신 중**(`item.price`) — 그래서 평가손익/평가금액/수익률을 `getHoldings()` 스냅샷 값 그대로 쓰면 "현재가는 실시간인데 손익은 마지막 주문 시점에 멈춰있는" 불일치가 생김. `averagePrice`/`quantity`(주문 체결 때만 바뀜)를 실시간 `item.price`와 조합해서 클라이언트에서 재계산하면 항상 최신 유지됨
- 색상 컨벤션: `is-up`/`is-down` 클래스 + `--color-up`/`--color-down` 변수가 이미 `StockListTable`(`.stock-list-table .is-up/.is-down`, 등락률에 사용 중)과 `HoldingsTable`에 있음 — 새로 안 만들고 그대로 재사용
- `OrderForm.css`의 `.order-form__field`/`.order-form__field-label`/`.order-form__field-value`가 이미 2열 그리드(`.order-form__grid`)로 짜여 있어 새 필드 추가가 쉬움

## 수정 파일
### `stock/components/StockListTable.tsx`
- `holdingStockIds: Set<number>` + `holdingQuantities: Map<number, number>` 두 state를 `holdingsById: Map<number, Holding>` 하나로 통합(`assets/api/holdings`의 `Holding` 타입 import)
- `tab === "holdings"`일 때 컬럼을 다르게 렌더링:
  - **보유 종목**: 종목명 / 보유수량 / 평단가 / 평가손익 / 평가금액 / 현재가 / 수익률 (거래량·등락률 없음)
  - **전체 종목**: 기존 그대로(종목명 / 현재가 / 등락률 / 거래량)
- 평가손익/평가금액/수익률은 `holdingsById.get(item.stockId)`의 `averagePrice`/`quantity`와 실시간 `item.price`를 조합해 매 렌더마다 계산(서버 스냅샷 필드는 안 씀):
  - 평가금액 = `item.price * quantity`
  - 평가손익 = `(item.price - averagePrice) * quantity`
  - 수익률 = `averagePrice > 0 ? (item.price - averagePrice) / averagePrice * 100 : 0`
- 평가손익/수익률에 기존 `is-up`/`is-down` 클래스 재사용

### `stock/components/OrderForm.tsx`
- `side === "SELL" && holding`일 때 "평단가" 필드 추가(`.order-form__field` 재사용, "주문 가능 자산" 옆 등)
- `pendingOrderRef`에 담는 값을 `{ side, quantity }` → `{ side, quantity, averagePrice }`로 확장 — 체결 이벤트 도착 시점엔 `holding` prop이 이미 바뀌었을 수 있어 제출 시점 값을 스냅샷(기존 side/quantity 캡처 패턴과 동일한 이유)
- FILLED 처리에서 `resultSide === "SELL"`이고 스냅샷된 `averagePrice`가 있으면 실현손익 계산해서 성공 토스트에 세 번째 줄로 추가: `(event.executedPrice - averagePrice) * event.quantity`원 (+수익률 %), 부호에 따라 `is-up`/`is-down` 스타일

### `stock/components/OrderForm.css`
- 평단가 필드는 기존 `.order-form__field-value` 그대로 사용(추가 스타일 불필요)
- 토스트 손익 줄 색상용 클래스 1~2개만 추가(`--color-up`/`--color-down` 재사용)

## 이유
- 리스트(빠르게 훑어보기)와 주문폼(실제 결정 순간) 둘 다에 반영하는 이유: 목적이 다름 — 리스트는 "내 보유 종목 중 뭐가 잘 되고 있나" 개요, 주문폼은 "지금 이 종목을 팔면 어떻게 되나"의 확정 순간
- 손익을 서버 스냅샷이 아니라 클라이언트에서 재계산하는 이유: 이미 실시간으로 갱신되는 현재가와 정합성을 맞추기 위함(위 배경조사 참고)
- `/assets`의 `HoldingsTable.tsx`는 안 건드리는 이유: 이미 필요한 컬럼이 다 있음

## 안 할 일
- 매도 전 "예상 손익" 실시간 미리보기(현재가 vs 평단가를 제출 전에 미리 계산해서 보여주는 것) — 이번엔 평단가 표시 + 체결 후 실현손익까지만. 요청 문구("팔았을 때 얼마 벌고 얼마 잃는지")가 체결 결과 기준이라 이걸로 충분하다고 판단, 필요해지면 후속 작업
- 매수(BUY) 쪽 손익 안내 — "매도할 때"로 명시된 요청이라 범위 밖(매수는 애초에 실현손익 개념이 없음)
- `assets/components/HoldingsTable.tsx` 수정 — 범위 밖(이미 충분함)
- 백엔드 API/DTO 변경 — 전부 이미 있는 필드 조합만으로 계산

## 테스트 방법
- `pnpm check`(lint+typecheck+build) 통과
- `/stock/list` "보유 종목" 탭: 평단가/평가손익/평가금액/수익률 컬럼이 실시간 시세 틱에 맞춰 갱신되는지, "전체 종목" 탭은 기존 그대로인지(회귀 없음)
- 매도 폼: 보유 종목 선택 시 평단가 필드 노출, 매도 체결 후 토스트에 실현손익(부호·색상 포함) 정상 표시되는지
- 회귀: 탭 전환, 검색, 정렬, 페이지네이션 정상 동작

## 구현 중 변경된 부분 (Plan 대비)
- `OrderForm.tsx`의 "평단가" 필드는 처음엔 추가했다가 사용자 지시로 제거(2026-09-17) — "보유 종목" 탭에 이미 평단가 컬럼이 생겨서 주문폼에서 또 보여주는 게 중복이라고 판단. 매도 체결 후 실현손익 토스트는 그대로 유지

## 상태
```
implementation: complete
verification: eslint/tsc --noEmit/build-nolog 통과, 수동 확인 필요
commit: pending
next_task: -
```
