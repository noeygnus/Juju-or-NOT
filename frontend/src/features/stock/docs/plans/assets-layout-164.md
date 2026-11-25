# Plan — 자산 페이지 레이아웃 + 보유종목 + 거래내역 (S15P21A401-164)

브랜치: `feature/front/S15P21A401-164-assets-layout`
Jira: `S15P21A401-164` "[FE] 자산 페이지 레이아웃 및 보유종목, 거래내역 구현" — 사용자의 보유 자산 목록과 평가 금액 및 수익률을 확인할 수 있는 페이지를 구현. (진행중, Low)

참고 이미지: `자산 현황.png` (Figma에 아직 `/assets` node-id가 없어 사용자가 직접 제공한 레퍼런스). 이미지 속 4블록(내 자산 현황 / 보유 자산 상세 테이블+거래내역 탭 / 일별 손익 캘린더 / 투자 기록 패널) 중, **1·2번(자산 현황 + 보유종목/거래내역)까지 이번 Task 스코프**로 확정 (2026-09-10, Jira 제목도 이에 맞춰 갱신됨). 3·4번(캘린더, 날짜별 투자 기록)은 PHASE.md Phase3 T3 몫으로 다음 Task.

## 목표
`/assets` placeholder를 실제 페이지로 교체: 배너 → 내 자산 현황 카드 → 보유 자산 상세(보유종목/전체 거래내역 탭).

## 수정/신규 파일
- `assets/api/portfolio.ts` 신규 (← `stock/api/portfolio.ts` 이동). `dayChange`/`dayChangeRate` 필드 추가 (전일 대비 표시용)
- `assets/api/holdings.ts` 신규 (← `stock/api/holdings.ts` 이동). 종목 4개로 확장(AT/CM/BT/EN)
- `assets/api/transactions.ts` 신규 — 거래내역 mock (날짜/종목/매수매도/수량/단가)
- `stock/api/portfolio.ts`, `stock/api/holdings.ts` 삭제
- `stock/components/AssetSummaryCard.tsx`, `stock/components/StockDetailPanel.tsx`, `stock/components/StockListTable.tsx`, `stock/components/HoldingSummaryCard.tsx`, `stock/components/OrderForm.tsx` — import 경로만 `../../assets/api/...`로 수정, 동작 변경 없음
- `assets/components/AssetsSummaryCard.tsx`(+`.css`) 신규 — 총자산/총손익/총수익률 3열 + 전일 대비. 캐릭터 일러스트는 에셋 없어 생략
- `assets/components/HoldingsTable.tsx` 신규 — 보유종목별 종목명/보유수량/평가손익/평가금액/현재가/수익률/매입금액/평균단가 (현재가는 `stock/api/stockRanking.ts` 재사용)
- `assets/components/TransactionsTable.tsx` 신규 — 날짜/종목명/구분/체결수량/체결단가/체결금액
- `assets/components/AssetsDetailPanel.tsx`(+`.css`) 신규 — "보유 종목 (N)"/"전체 거래내역" 탭 스위처 컨테이너, 두 테이블의 공용 스타일(`.assets-table`) 보유
- `assets/AssetsPage.tsx` 교체, `assets/AssetsPage.css` 신규 — `StockBanner`+`MarketStatusMini` → `AssetsSummaryCard` → `AssetsDetailPanel`

## 이유
- `portfolio.ts`/`holdings.ts`는 STRUCTURE.md 소유권 표 기준 Portfolio 도메인(`assets/`) 소관인데 `stock/api/`에 잘못 위치해 있었음 (`#151`/`#154` 작업 중 임시로 만듦). 지금 정확히 이 데이터를 쓰는 화면을 만드니 바로잡음
- 캘린더/날짜별 투자기록은 날짜 상호작용이 얽힌 별도 UI라 범위 분리 (Phase3 T3)

## 안 할 일
- 일별 손익 캘린더
- 날짜 선택 시 투자 기록 패널
- 문서(PHASE.md/PROGRESS.md/STRUCTURE.md) 갱신 — 전체 자산 화면(캘린더까지) 완료 시점에 한 번에 정리

## 추가 (필터/페이지네이션, 2026-09-10)
사용자 요청으로 거래내역 탭에 필터/페이지네이션을 이번 Task에 바로 포함(원래는 T3 캘린더 연동 때로 미루자고 제안했으나 사용자가 지금 하기로 결정).
- `assets/components/TransactionsTable.tsx` — 종목명 검색 + 구분(전체/매수/매도) 필터, 페이지네이션(10개씩, `StockListTable`과 동일 패턴)
- `assets/api/transactions.ts` — mock 12건으로 확장(페이지네이션 확인용)
- `assets/components/AssetsDetailPanel.css` — `.assets-table__controls`/`__search`/`__filter`/`__pagination`/`__page-*` 스타일 추가

## 알려진 이슈 (해결 안 함, 기록만)
종목 식별자 불일치(`code` string vs 백엔드 `stockId` number) — `PHASE.md`의 "확인 필요" 섹션에 기록함. 실 API 연동 Task에서 stock 도메인 전체 교체 필요.

## 테스트 방법
- `pnpm check` — 통과 확인 (필터 추가 후 재확인 완료)
- `/assets` 수동 확인 (레이아웃 + 자산현황 + 보유종목/거래내역 탭 + 검색/필터/페이지네이션) — **사용자 확인 완료**
- 회귀: `/stock` 메인 `AssetSummaryCard`, `/stock/list/:code`의 `StockDetailPanel`(보유현황 카드, 투자가능자금, 매수/매도 폼)·`StockListTable`(보유 종목 탭) — **사용자 확인 완료**

## 상태
```
implementation: complete
verification: passed (pnpm check + 사용자 수동 확인 완료)
commit: pending
next_task: 일별 손익 캘린더 + 날짜별 투자 기록 (Phase3 T3, 같은 Jira #164 확장 여부는 다음 착수 시 확인)
```
