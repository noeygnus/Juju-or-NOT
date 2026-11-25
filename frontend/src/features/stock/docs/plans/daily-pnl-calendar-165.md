# Plan — 일별 손익 캘린더 (S15P21A401-165)

브랜치: `feature/front/S15P21A401-165-daily-pnl-calendar`
Jira: `S15P21A401-165` "[FE] 일별 손익 캘린더 구현" — 사용자의 거래 내역을 조회하고 기간별로 확인할 수 있는 기능을 구현. (해야 할 일, Low)

참고 이미지: `자산 현황.png`의 우측 블록 2개 — "일별 손익 캘린더"(월 그리드, 날짜별 손익 색상) + "9월 2일 투자 기록"(날짜 클릭 시 그날 매수/매도 종목 리스트). PHASE.md Phase3 T3.

CLAUDE.md 기술스택 확정: 캘린더는 라이브러리 없이 커스텀 그리드.

## 목표
`/assets` 페이지를 2열 레이아웃으로 재구성: 좌(내 자산 현황+보유자산상세, 기존) / 우(일별 손익 캘린더 + 선택 날짜 투자 기록, 신규).

## 수정/신규 파일
- `assets/api/dailyPnl.ts` 신규 — `DailyPnl{date, amount, rate}`, `getDailyPnl(yearMonth)`. `stockDetail.ts`의 시드 기반 pseudo-random 패턴 재사용(날짜 문자열 시드 → 같은 날짜는 새로고침해도 같은 값)
- `assets/components/PnlCalendar.tsx`(+`.css`) 신규 — 월 그리드(일~토), 이전/다음달 네비게이션 + "오늘" 버튼, 날짜 셀에 손익 금액 표시(구간별 색상: 10만+/1만~10만/0/-1만~-10만/-10만 이하 + 범례), 날짜 클릭 시 `onSelectDate` 콜백
- `assets/components/DailyRecordPanel.tsx`(+`.css`) 신규 — 선택된 날짜의 일손익/일수익률 + 그날 거래내역(`transactions.ts`를 date로 필터) 미니 테이블, 닫기 버튼
- `assets/AssetsPage.tsx`, `assets/AssetsPage.css` 수정 — 2열 그리드로 재구성, `selectedDate` state는 페이지에서 관리(캘린더↔기록패널 공유)

## 이유
- 캘린더/거래내역 상호작용이 얽혀 있어 별도 Task로 분리했던 것 (지난 Task `#164`에서 미룸)
- 일손익 데이터는 백엔드에 해당 엔티티/API가 없어 완전 mock (Portfolio와 동일 사정)

## 안 할 일
- 실제 API 연동
- 캘린더 날짜 선택과 URL 동기화 (페이지 로컬 state로 충분, 레퍼런스 이미지에도 없음)

## 추가 (UI 폴리싱, 2026-09-10)
- 거래내역 있는 날짜에 우측 상단 점(dot) 표시, 오늘 이후 날짜는 데이터 없음 처리(비활성화)
- 손익 금액을 만원 단위로 축약 표시(`formatCellAmount`, 예: `-6.7만`) — 셀 너비 균일화(`min-width:0`)로 인한 잘림 방지
- "오늘" 날짜 별도 표시는 제거(요청), 선택한 날짜만 셀 테두리로 표시
- 범례를 가로 한 줄로(라벨 축약 없이 "이상"/"이하" 텍스트 유지, 간격 16px)
- 내 자산 현황 카드에 "전일 대비" 라벨 텍스트 추가

## 부수적으로 고친 버그 (이번 브랜치에서 발견, 범위 밖이라 최소 수정만)
`StockDetailPanel.tsx` 캔들스틱 차트가 아예 안 뜨는 치명적 버그 발견 및 수정. 원인: 차트 생성 `useEffect`가 `[]` 의존성이라 `detail===null`인 첫 렌더(차트 컨테이너 미존재) 때만 실행되고 끝남 → `detail` 로드 후 컨테이너가 생겨도 재실행 안 됨. `[detail !== null]`로 의존성 변경해서 데이터 로드 시점에 한 번만 재실행되도록 수정(종목 전환 시 차트 재생성은 안 되게 boolean으로 처리, 기존 `setData` 갱신 방식 유지). 코드리뷰로 발견된 나머지 이슈(OrderForm 상태/검증, StockRankingPreview Top5, 에러 처리, stock↔assets 순환 의존)는 `PHASE.md` "확인 필요"에 기록, 별도 `fix` 브랜치에서 처리 예정.

## 테스트 방법
- `pnpm check` — 통과
- `/assets` 수동 확인: 월 이동/오늘 버튼, 날짜 클릭 시 투자 기록 패널 표시, 거래 없는 날짜 클릭 시 빈 상태 문구, 미래 날짜 비활성화, 거래 있는 날짜 dot 표시 — **사용자 확인 중(UI 폴리싱 여러 차례 반영)**
- 회귀: 기존 `AssetsSummaryCard`/`AssetsDetailPanel` 정상 동작, `StockDetailPanel` 차트 정상 렌더링 확인 필요

## 상태
```
implementation: complete
verification: pnpm check passed / 최종 사용자 육안 확인 진행 중
commit: pending
next_task: 랭킹(Phase5) 작업 후 복귀, fix 브랜치에서 PHASE.md "확인 필요"의 버그 2~6번 처리
```
