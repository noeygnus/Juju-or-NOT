# PLAN — Phase 1 T1: 시장상태 & 투자금요약 (S15P21A401-107, S15P21A401-112)

> ⚠️ **대체됨 (2026-09-09)**: 사용자가 Jira `#151`([FE] 주식 메인 페이지 UI 구현)을 새로 만들어 이 작업을 진행하기로 함. 실제 작업은 `docs/plans/stock-main-ui-151.md`를 따른다. 이 파일은 최초 설계 기록으로만 보존.

## 상태
```
implementation: not-started
verification: not-run
commit: n/a
next_task: n/a (P1로 보류 — ../PHASE.md "일정 재검토" 섹션 참고, Phase1~3 P0 세로 흐름 완료 후 착수)
```

## ⚠️ 착수 전 재검토 필요 (2026-09-09 리뷰)
- **로컬 tick 문제**: 아래 "구현 순서" 2번의 "1초마다 로컬에서 tick"은 Domain Notes의 "클라이언트가 독립적으로 시간을 계산하지 않는다" 원칙과 충돌한다. 착수 시 서버가 주기적으로 현재 시각을 알려주는 패턴(더미 단계에서도 폴링/구독 흉내)으로 재설계할 것.
- **파일 경로가 이미 낡음**: 이 Plan은 Task 0가 "StockPage를 pages/로 이동"까지 확장되기 전에 작성됐다. 아래 "수정/생성 파일" 표의 `StockPage.tsx` 이동 항목은 이미 Task 0에서 완료됐으므로, 착수 시 현재 코드 상태를 다시 확인하고 표를 갱신할 것.

## 목표
`/stock` 페이지에 실제 시장상태바(#107)와 투자 가능 자금(#112)을 표시한다.
백엔드 API가 아직 없어 더미 데이터로 진행하고, 나중에 실 API로 교체하기 쉽도록 인터페이스를 분리한다.

## 배경 / 참고
- Jira `#107`, `#112`: Acceptance Criteria 없음, 한 줄 설명만 존재 (조회 시점: 2026-09-09)
- **백엔드 실제 코드 확인 결과 REST 컨트롤러가 하나도 없음** (`Stock`, `DailyPrice` 엔티티/레포지토리만 존재). Portfolio/Ranking/News 도메인은 엔티티조차 없음. Notion API 명세는 아직 코드로 구현 안 된 설계 문서 상태
- Figma "주식 메인" 화면 중 "내 자산 현황" 박스(총자산/미니차트)는 Phase3(자산) 소관이라 이번 Task에서 제외. `#112`(투자 가능 자금)만 간단한 별도 카드로 표시하기로 사용자 승인
- 랭킹 위젯(Phase5), 브리핑 카드(Phase4), 챗봇 버튼(범위 미확정)도 이번엔 생략
- 코드 컨벤션상 `stock/` 아래 `pages/`, `components/`, `api/`로 구조 분리 필요 (CLAUDE.md, `profile` 폴더 참고) — 지금 `StockPage.tsx`가 `stock/` 바로 아래 있어서 이번에 `pages/`로 이동

## 수정/생성 파일
| 파일 | 작업 | 이유 |
|---|---|---|
| `src/features/stock/pages/StockPage.tsx` | 이동 + 수정 | 기존 placeholder를 `pages/`로 옮기고 실제 콘텐츠로 교체 |
| `src/features/stock/StockPage.tsx` | 삭제 | 위치 이동 |
| `src/app/App.tsx` | 수정 | import 경로를 `features/stock/pages/StockPage`로 변경 |
| `src/features/stock/components/MarketStatusBar.tsx` (+`.css`) | 신규 | 날짜/장상태뱃지/진행바(09:00~15:30)/장마감 카운트다운 |
| `src/features/stock/components/AvailableBalanceCard.tsx` (+`.css`) | 신규 | 투자 가능 자금 표시용 심플 카드 |
| `src/features/stock/api/marketStatus.ts` | 신규 | 시장상태 mock 데이터 + 타입. `getMarketStatus()`가 Promise 반환 (나중에 fetch로 교체 쉽게) |
| `src/features/stock/api/portfolio.ts` | 신규 | 투자 가능 자금 mock 데이터 + 타입. `getAvailableBalance()` |

## 구현 순서
1. `api/marketStatus.ts`, `api/portfolio.ts` mock 함수 작성 (Promise 반환)
2. `MarketStatusBar` 컴포넌트 — 날짜/뱃지/진행바/카운트다운, 1초마다 로컬에서 tick
3. `AvailableBalanceCard` 컴포넌트 — 심플 스탯 카드
4. `StockPage`를 `pages/`로 이동하고 두 컴포넌트 조합해서 렌더 (T2가 이어서 추가할 자리 남겨둠)
5. `App.tsx` import 경로 수정
6. lint/build/dev 확인

## 테스트 방법
- `pnpm lint`, `pnpm build-nolog` 통과
- `pnpm dev-nolog`로 `/stock` 접속 — 카운트다운이 실제로 줄어드는지, 투자 가능 자금이 표시되는지 확인
- Task 0에서 만든 다른 라우트(`/main`, `/ranking`, `/news`, `/game`, `/mypage`)에 회귀 없는지 확인

## 예상 리스크
- 카운트다운 로직에서 마감 시각이 지난 경우 음수가 뜨지 않게 클램프 처리 필요
- `StockPage` 파일 이동 시 import 경로 누락 → 빌드 에러로 바로 드러남 (낮은 리스크)

## 이번 Task에서 하지 않을 일
- 총자산/평가손익/미니차트 (Phase3 자산 화면 소관)
- 랭킹/브리핑 위젯 (Phase4/5 소관)
- 실 API 연동 (백엔드에 해당 엔드포인트 자체가 없음)
- 종목목록/실시간순위 (T2에서 진행)
