# PLAN — 주식 메인 페이지 UI 구현 (S15P21A401-151)

## 상태
```
implementation: complete
verification: passed (pnpm check 통과)
commit: pending
next_task: phase1-t2 (종목목록, /stock/list) 또는 사용자 지정
```

## 목표
`/stock`(주식 메인) 배너 아래에 시장상태(#107 상당)와 투자 가능 자금(#112 상당)을 실제 UI로 구현한다. 기존에 P1로 미뤄뒀던 `plans/phase1-t1-market-status-balance.md`를 이 Jira 티켓(#151) 기준으로 다시 가져와 진행하되, 거기 남겨둔 캐비어트(로컬 tick 문제)를 반영해서 설계를 고친다.

## 배경 / 참고
- Jira `S15P21A401-151`: "[FE] 주식 메인 페이지 UI 구현", 설명 없음, Epic 투자(#12) 직속, Highest 우선순위, 2026-09-09 생성
- 지금 `/stock`엔 배너(`stock_banner.png`) + placeholder 패널만 있음
- 백엔드에 여전히 REST 컨트롤러 없음 → 더미 데이터로 진행
- **로컬 tick 캐비어트 반영**: 클라이언트가 독립적으로 카운트다운을 계산하지 않고, "서버가 주기적으로 현재 상태를 알려준다"를 흉내낸다 — `setInterval`로 직접 감산하는 대신, mock `getMarketStatus()`를 몇 초 간격으로 다시 호출해서 상태를 갱신하는 폴링 패턴으로 구현
- Figma "내 자산 현황"(총자산/미니차트), 랭킹 위젯, 브리핑 카드, 챗봇 버튼은 이번에도 제외 (다른 Phase 소관, 이전에 사용자 승인받은 범위 그대로 유지)

## 수정/생성 파일
| 파일 | 작업 | 이유 |
|---|---|---|
| `src/features/stock/components/MarketStatusBar.tsx` (+`.css`) | 신규 | 날짜/장상태뱃지/진행바(09:00~15:30)/장마감 카운트다운. 폴링 방식으로 갱신 |
| `src/features/stock/components/AvailableBalanceCard.tsx` (+`.css`) | 신규 | 투자 가능 자금 표시용 심플 카드 |
| `src/features/stock/api/marketStatus.ts` | 신규 | 시장상태 mock 데이터 + 타입, `getMarketStatus()` (Promise 반환, 나중에 fetch로 교체 쉽게) |
| `src/features/stock/api/portfolio.ts` | 신규 | 투자 가능 자금 mock 데이터 + 타입, `getAvailableBalance()` |
| `src/features/stock/pages/StockPage.tsx` | 수정 | placeholder 패널을 실제 컴포넌트 조합으로 교체 (배너는 유지) |

## 구현 순서
1. `api/marketStatus.ts`, `api/portfolio.ts` mock 함수 작성
2. `MarketStatusBar` — 날짜/뱃지/진행바/카운트다운, `setInterval`로 몇 초마다 `getMarketStatus()` 재호출(폴링), 로컬에서 직접 감산 안 함
3. `AvailableBalanceCard` — 심플 스탯 카드
4. `StockPage`에서 배너 아래 두 컴포넌트 배치
5. lint/typecheck/build/dev 확인

## 테스트 방법
- `pnpm check` 통과
- `pnpm dev-nolog`로 `/stock` 접속 — 시장상태/투자가능자금이 표시되는지, 몇 초 뒤 폴링으로 값이 갱신되는지 확인
- `/stock/list`, `/assets`, `/ranking`, `/news`, `/main`, `/game`, `/mypage`에 회귀 없는지 확인

## 예상 리스크
- 폴링 간격이 너무 짧으면 불필요한 리렌더 → 5~10초 정도로 설정
- 마감 시각 지난 경우 음수 방지 클램프 필요

## 이번 Task에서 하지 않을 일
- 총자산/평가손익/미니차트 (Phase3 자산 화면 소관)
- 랭킹/브리핑 위젯, 챗봇 버튼 (Phase5/6 소관)
- 실 API 연동 (백엔드에 해당 엔드포인트 없음)
