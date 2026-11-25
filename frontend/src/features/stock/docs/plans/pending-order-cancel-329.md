# Plan — 예약 주문 취소 (S15P21A401-329)

브랜치: `feature/front/S15P21A401-329-pending-order-cancel`
Jira: `S15P21A401-329` "[FE] 예약 주문 취소 기능"
관련: `#327`(접수) → `#330`(목록, dev에 머지됨) → `#329`(이번, 마지막). `docs/plans/limit-order-327.md`에 순서 기록됨.

## 목표
`StockListTable`의 "미체결" 탭에 취소 액션을 추가해서, 사용자가 자신의 예약(PENDING) 주문을 취소할 수 있게 한다.

## 배경 조사
- 백엔드 `DELETE /api/v1/orders/{orderId}`(`OrderController.cancelOrder()`) 이미 존재. PENDING 주문만 취소 가능, **멱등**(재요청도 200). 성공 시 서버가 `portfolioRealtimePublisher.publish(userId)`도 같이 호출해서 자산 현황 push까지 발생(이미 구현돼 있음 — `#330`에서 발견한 "접수 시엔 push 없음" 갭과는 무관, 취소는 처음부터 잘 되어 있었음)
- 확인 모달: 코드베이스에 기존 confirm/모달 컨벤션이 없어서(네이티브 `window.confirm` 검토했으나 사용자가 커스텀 UI로 결정) 이번에 신규로 작은 확인 모달 컴포넌트를 만든다. `NewsIssueDetailModal.tsx`의 오버레이/패널 구조(`role="dialog"`, `aria-modal`, 오버레이 클릭 시 닫힘, 패널 클릭은 전파 차단)를 참고 패턴으로 재사용

## 수정 파일
1. **`stock/api/orders.ts`**
   - `cancelOrder(orderId: string): Promise<void>` 신규 (`apiDelete(\`/api/v1/orders/${orderId}\`)`)
2. **`stock/components/CancelOrderConfirmModal.tsx`** (+ `.css`, 신규)
   - props: `order: PendingOrder`, `stockName: string`, `isSubmitting: boolean`, `onConfirm: () => void`, `onClose: () => void`
   - "{종목명} {매수/매도} 예약을 취소할까요?" + 수량/지정가 요약 표시, "취소하기"/"닫기" 버튼. `isSubmitting` 중엔 "취소하기" 비활성화
3. **`stock/components/StockListTable.tsx`** (+ `.css`)
   - "미체결" 탭 테이블에 "취소" 컬럼(정렬 불가) 추가, 각 행에 취소 버튼
   - `cancelTarget: PendingRow | null`, `cancelingOrderId: string | null` state 추가
   - 취소 버튼 클릭 → `cancelTarget` 세팅 → 모달 표시 → 확인 시 `cancelOrder()` 호출
   - 성공: `pendingOrders`에서 로컬로 즉시 제거(재조회 안 기다림) + `toast.success("예약 주문을 취소했어요.")` + 모달 닫기. 서버가 보내는 `/queue/portfolio` push도 뒤따라와서 다른 화면(주문가능금액 등)도 갱신됨
   - 실패: `err instanceof ApiError ? err.message : 기본 문구`로 `toast.error(...)` (`#327`의 기존 에러 처리 컨벤션과 동일), 모달은 유지(재시도 가능하게)

## 이유
- 로컬에서 즉시 제거하는 이유: `DELETE`가 200을 반환하면 서버 기준으로 이미 취소가 확정된 것이므로, 재조회를 기다릴 필요 없이 바로 화면에 반영하는 게 자연스러움(멱등이라 혹시 뒤늦게 재조회가 와도 결과는 같음)
- 커스텀 모달을 별도 컴포넌트로 분리하는 이유: `StockListTable.tsx`가 이미 크고(500줄+), 모달 로직을 인라인하면 더 커짐 — 기존 `NewsIssueDetailModal`처럼 독립 컴포넌트로 분리하는 게 이 코드베이스 컨벤션과 일치

## 안 할 일
- 취소 사유 입력, 여러 개 일괄 취소, 취소 취소(undo)
- 확인 모달 재사용을 위한 공용 컴포넌트화(`shared/ui/`로 승격) — 지금은 이 기능 전용으로만 만들고, 다른 곳에서 확인 모달이 또 필요해지면 그때 승격 검토

## 테스트 방법
- `pnpm check` (baseline 무관 에러 제외 신규 에러 없는지)
- 장중 지정가 예약 접수 → "미체결" 탭에서 취소 버튼 클릭 → 모달 뜨는지 → "취소하기" 클릭 → 목록에서 바로 빠지는지 + 성공 토스트
- 모달에서 "닫기"(또는 오버레이 클릭) → 취소 안 되고 모달만 닫히는지
- 이미 취소된 주문에 재시도(멱등) → 에러 없이 정상 처리되는지
- 네트워크 에러/이미 체결된 주문 취소 시도 등 실패 케이스 → 에러 토스트 뜨고 모달 유지되는지

## 상태
```
implementation: complete
verification: eslint+tsc+build-nolog passed (baseline 6건 무관 에러 제외 신규 에러 없음), 브라우저 수동 확인 필요
commit: pending
next_task: 없음 (예약 매수/매도 관련 Task 3개 모두 완료)
```
