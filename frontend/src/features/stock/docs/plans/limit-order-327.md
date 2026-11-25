# Plan — 예약(지정가) 매수/매도 주문 접수 (S15P21A401-327)

브랜치: `feature/front/S15P21A401-327-limit-order`
Jira: `S15P21A401-327` "[FE] 예약 매수/매도 기능" (설명/AC 없음, 담당자 본인, 진행 중)
관련(별도 브랜치로 분리, 이번 스코프 아님): `S15P21A401-330`([FE] 내 미체결 예약 목록), `S15P21A401-329`([FE] 예약 주문 취소 기능) — 사용자 결정(2026-09-22)으로 3개 브랜치로 분리 진행. 순서: 327(접수) → 330(목록) → 329(취소)
참고 자료: 백엔드 전달 문서 `~/Downloads/limit-order-api.md` (지정가 예약 주문 API 전체 스펙)

## 목표
기존 시장가 전용 `OrderForm`에 지정가(LIMIT) 주문 옵션을 추가해서, 사용자가 시장가/지정가를 선택해 매수·매도를 접수할 수 있게 한다. 목록 조회·취소는 다음 Task(#330/#329)에서 이어서 처리.

## 배경 조사
- `POST /api/v1/orders`가 시장가·지정가 **공용** 엔드포인트로 이미 있음(`orderType` 생략 시 `MARKET`). 응답은 항상 202: 시장가는 `status: "ACCEPTED"`(즉시 체결 대기, 기존과 동일), 지정가는 `status: "PENDING"`(접수만 되고 체결 이벤트 없음 — 가격 도달 시에만 `/user/queue/orders`로 `FILLED` 옴)
- 지정가 예약도 **장중에만 접수 가능**(폐장 시 `409 MARKET_CLOSED`) — 기존 `OrderForm`의 `isMarketOpen` 체크(클라이언트에서 미리 막고 팝업 표시)를 그대로 재사용 가능
- 지정가 접수 즉시 자금/수량이 선점됨(매수: `지정가×수량`만큼 주문가능금액 감소) → `useAssetSummary.ts`가 현재 "체결(FILLED) 이벤트"만 트리거로 재조회하는데, 지정가 접수는 그 이벤트가 안 오므로 이대로면 "주문 가능 자산" 표시가 갱신 안 됨. 문서에 신규로 `/user/queue/portfolio`(가용값 변동 시 push)가 명시돼 있어 이걸 트리거로 추가해야 함 — `useAssetSummary.ts`의 기존 주석("백엔드에 자산 전용 실시간 큐가 아직 없어 체결 이벤트로 대체")이 이제 안 맞음, 이번에 갱신
- `/user/queue/portfolio`의 페이로드 필드는 문서에 명시 안 됨("자산 현황 갱신"만 기술) → 페이로드 파싱 없이 수신 시 무조건 재조회하는 트리거로만 사용(기존 FILLED 트리거 패턴과 동일)
- `httpClient.ts`의 `ApiError`가 이미 백엔드 `message` 필드를 그대로 담아옴(한글 안내문) → 지정가 접수 실패(`MARKET_CLOSED`/`INSUFFICIENT_BALANCE`/`INVALID_LIMIT_PRICE` 등)는 별도 코드→메시지 매핑 없이 `ApiError.message`를 그대로 토스트로 띄우면 충분(기존 `REJECT_MESSAGES`는 WS 체결 이벤트의 `reason` 전용이라 역할이 다름, 그대로 유지)

## 수정 파일
1. **`stock/api/orders.ts`**
   - `OrderType = "MARKET" | "LIMIT"` 타입 추가
   - `placeOrder(stockId, side, quantity, options?: { orderType?: OrderType; limitPrice?: number })` 로 시그니처 확장 (기본값 MARKET, 기존 호출부 호환)
   - 반환값을 `orderId: string` → `{ orderId: string; status: "ACCEPTED" | "PENDING" }`로 변경 (호출부인 `OrderForm.tsx`도 같이 수정)
   - 신규: `subscribePortfolioUpdates(onCash: () => void)` — `/user/queue/portfolio` 구독, 페이로드 무시하고 트리거만

2. **`stock/hooks/useAssetSummary.ts`**
   - `subscribePortfolioUpdates()` 구독 추가해서 refresh 트리거에 포함 (기존 FILLED 트리거는 이중 안전망으로 유지)
   - 주석 갱신("아직 없다" → "지정가 예약 접수/취소/만료 시 갱신")

3. **`stock/components/OrderForm.tsx`** (+ `.css`)
   - `orderType` state(`"MARKET" | "LIMIT"`, 기본 MARKET) + UI 토글 추가 (매수/매도 탭 아래에 두 번째 탭 그룹으로, 기존 `.order-form__side-tabs` 스타일 재사용)
   - "주문 가격" 필드: MARKET이면 기존처럼 읽기 전용 현재가, LIMIT이면 편집 가능한 스테퍼(현재가로 초기값, 1원 이상 정수)로 전환
   - `expectedAmount`/매수 시 `maxQuantity` 계산 기준을 LIMIT일 땐 `limitPrice`로 교체(시장가는 기존 `currentPrice` 그대로)
   - `side`/`orderType` 전환 시 수량·지정가 상태 초기화(종목 전환 시 이미 있는 스테일 상태 방지 관례 유지)
   - 제출 분기:
     - 서버 응답 `status === "ACCEPTED"`(시장가) → 기존 흐름 그대로(체결 대기 15초 타임아웃 + FILLED/REJECTED 토스트)
     - 서버 응답 `status === "PENDING"`(지정가) → 그 자리에서 바로 "예약 주문이 접수됐어요. 지정가에 도달하면 체결돼요." 성공 토스트, `/queue/orders` 대기 없이 종료(수량 초기화)
   - 접수 실패(`catch`): `ApiError`면 `err.message`를 그대로 토스트, 아니면 기존 fallback 문구
   - 장마감 시 지정가도 기존 `showClosedPopup` 그대로 적용(추가 로직 불필요)

## 이유
- 백엔드가 시장가/지정가를 한 엔드포인트로 묶어서 설계했으므로 프론트도 기존 `OrderForm`을 확장하는 쪽이 자연스러움(별도 폼 신설 시 중복 큼)
- `/queue/portfolio` 트리거를 이번에 넣는 이유: 지정가 접수 자체가 "주문 가능 자산"에 즉시 영향을 주는데, 그 갱신 신호가 이 화면(OrderForm)에서 바로 보여야 사용자가 자금이 묶였다는 걸 인지함 — 목록/취소 기능(#330/#329)과 무관하게 이번 Task에서 필요

## 안 할 일
- 예약 목록 조회 UI(`GET /pending`) — `#330` 브랜치
- 예약 취소 UI(`DELETE /{orderId}`) — `#329` 브랜치
- `/queue/portfolio` 페이로드 필드 파싱(가용현금 값을 직접 반영) — 스펙 미확정이라 트리거 후 재조회(GET)로만 처리
- 지정가 주문 수정(가격/수량 변경) — API 자체가 없음
- 에러코드별 세분화된 안내 문구 매핑 — 서버 `message`로 충분하다고 판단, 필요시 나중에 추가

## 테스트 방법
- `pnpm check` (기존 baseline 6건 lint 에러는 이 Task 무관이라 그대로 있을 수 있음 — 새 에러만 없는지 확인)
- 장중: 시장가 매수/매도 기존 플로우 회귀 없는지(FILLED/REJECTED 토스트, 15초 타임아웃)
- 장중: 지정가 매수 예약 → PENDING 토스트 즉시 표시, "주문 가능 자산"이 `지정가×수량`만큼 바로 줄어드는지(`/queue/portfolio` 트리거 확인)
- 지정가 매도 예약 → 보유수량 기준 제출 가능 여부 확인
- 지정가 입력값 0 이하/미입력 시 제출 버튼 비활성화
- 장마감 시각에 지정가 시도 → 기존 "장이 마감되어..." 팝업 그대로 뜨는지
- 잔액 부족 등 409 응답 시 서버 `message` 그대로 토스트에 뜨는지

## 상태
```
implementation: complete
verification: eslint+tsc+build-nolog passed (baseline 6건 무관 에러 제외 신규 에러 없음), 브라우저 수동 확인 필요
commit: pending
next_task: S15P21A401-330 (미체결 예약 목록, StockListTable 3번째 탭)
```

## 세션 추가 변경 (Plan 승인 이후, 사용자 요청으로 마무리 단계에서 추가)
- `OrderForm.tsx` 지정가 입력창: `type="number"` → `type="text"` + `inputMode="numeric"`로 바꿔 `toLocaleString()` 콤마(천단위) 표시, 입력 시 숫자 외 문자 제거 후 파싱
- `StockDetailPanel.tsx`의 `<OrderForm>`에 `key={stockId}` 추가 — 종목 전환 시 지정가/수량/주문유형 상태가 새 종목 기준으로 리셋되도록 함(`PHASE.md` "확인 필요" 버그 #2 해소)
- `OrderForm.tsx` PENDING(지정가 접수) 성공 토스트를 기존 체결 토스트와 동일한 `<br />` 2줄 패턴으로 변경: "예약 주문이 접수됐어요." / "지정가에 도달하면 체결돼요."

## 확인했지만 이번엔 손 안 댄 것
- **지정가 주문이 실제로 체결될 때 토스트가 안 옴**: `PENDING` 응답 시 `pendingOrderId`를 세팅하지 않아 이후 `/user/queue/orders` 체결 이벤트를 구독하지 않기 때문 — 원래 이 Plan에 명시한 의도된 설계("PENDING이면 `/queue/orders` 대기 없이 종료"). 사용자 확인 결과, 실시간 체결 알림은 `#330`(미체결 예약 목록)에서 목록 UX와 함께 처리하기로 결정(2026-09-22)
