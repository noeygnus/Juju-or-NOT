# Plan — 뉴스 페이지: 장 시작 전 1번 세션도 잠기게 수정

브랜치: 현재 브랜치(`feature/front/S15P21A401-237-briefing-modal-design`)에서 이어서 진행. 별도 Jira 티켓 없음(대화 중 발견한 버그, 세션 UI 스타일 조정 작업 중 사용자가 직접 지적).

## 목표
`/news` 페이지에서 장 시작(09:00) 전에도 1번째 장 브리핑 버튼이 눌리는 버그 수정. 장 시작 전엔 1번 포함 전부 잠겨야 한다.

## 원인
`news/api/gameSession.ts`의 `getCurrentSessionInfo()`가 `sessionNo`를 `Math.max(1, ...)`로 무조건 최소 1로 바닥을 깔아서, 장 시작 전(`nowMs < openMs`)에도 `sessionNo=1`이 나옴. `isMarketOpen`은 별도로 계산되지만 `NewsPage.tsx`/`SessionPicker.tsx` 어디서도 쓰이지 않아서, "장 시작 전"이라는 정보가 세션 잠금 로직에 반영이 안 됨. `SessionPicker`의 `disabled={sessionNo > currentSessionNo}`는 `currentSessionNo`가 1인 한 1번을 항상 활성 상태로 둠.

## 수정 파일
1. `news/api/gameSession.ts`
   - `sessionNo` 계산을 `nowMs < openMs`(장 시작 전)이면 `0`, 그 외(장중~마감 후)엔 기존 로직(장중 진행 상황 기준 계산, 마감 후엔 36 고정)으로 분리. 마감 후(`nowMs >= closeMs`) 케이스는 지금도 `elapsedMinutes`가 하루 전체 길이로 클램프돼 자연스럽게 36이 나오므로 그대로 둠(그날 세션은 이미 다 끝났으니 전부 열람 가능한 게 맞음) — 손대는 건 "장 시작 전"만.
2. `news/components/SessionPicker.tsx`
   - `currentSessionNo === 0`일 때 배지 문구를 "지금은 0번째 장이에요!" 대신 "아직 장이 시작되지 않았어요"로 분기. 버튼 잠금(`disabled`)은 기존 `sessionNo > currentSessionNo` 로직 그대로 둬도 `currentSessionNo=0`이면 1~36 전부 잠기므로 추가 로직 불필요.
3. `news/components/NewsIssueList.tsx`
   - `sessionNo <= 0`이면 `getSessionBriefing()` API 호출 자체를 스킵(불필요한 무효 조회 방지)하고, 빈 상태 문구를 "이 장에는 표시할 이슈가 없어요." 대신 "아직 오늘 장이 시작되지 않았어요. 09:00에 첫 브리핑이 열려요!"로 분기.

## 추가 반영 (2026-09-22, 사용자 지시)
장 시작 전(자정~09:00)엔 "지금" 기준이 아니라 **전날 18:00 마감** 기준으로 날짜/시각을 보여줘야 한다는 지시 반영.
- `gameSession.ts`: `isBeforeOpen`이면 `gameDateLabel`을 하루 전 날짜로, `nowLabel`을 `18:00`(마감 시각)으로 계산
- `NewsIssueDetailModal.tsx`: `sessionInfo.sessionNo === 0`이면 "현재 N번째 장" 대신 "{날짜} {nowLabel} 마감 기준"으로 문구 분기

## 추가 반영 2 (2026-09-22, 사용자 지시 — 랭킹 도메인 확장)
랭킹 쪽도 같은 문제: `RankingTable.tsx`/`InvestmentRankingPreview.tsx`가 WS 실시간 보드가 한 번도 안 왔을 때(장 시작 전) REST에 갱신시각 필드가 없어서 `new Date().toISOString()`(실제 현재시각)으로 임시 대체하던 것을, 장 시작 전엔 전날 마감(18:00) 기준으로 보이게 수정.
- `ranking/utils/formatRankingTime.ts`: `fallbackUpdatedAtIso()` 신규 — 09:00 이전이면 전날 18:00, 아니면 그냥 현재시각
- `ranking/components/RankingTable.tsx`, `stock/components/InvestmentRankingPreview.tsx`: `boardAsOf ?? new Date().toISOString()` → `boardAsOf ?? fallbackUpdatedAtIso()`로 교체
- `MarketStatusBar`(카운트다운용, 실제 현재시각이 정확해야 함)는 이 처리 대상에서 제외(사용자 확인 완료) — "장 시작까지 N분" 계산이 실제 현재시각에 의존하기 때문

## 안 할 일
- `NewsSessionBar.tsx` — 어디서도 import 안 되는 미사용 컴포넌트라 이번 수정 범위에서 제외(발견만 기록)
- 실 서버 시각과의 정합성(백엔드 `GameClock`이 이미 평일 09:00~18:00 기준으로 정확히 판정하므로, 이 프론트 목업(`gameSession.ts`)도 언젠가 실 API로 교체 필요 — 기존에 이미 알려진 이슈, 이번엔 손 안 댐)

## 테스트 방법
- `pnpm check`
- 09:00 이전 시간대(또는 시스템 시계를 앞당겨서): `/news`에서 세션 배지가 "아직 장이 시작되지 않았어요"로 뜨는지, 1~36번 버튼 전부 비활성인지, 왼쪽 목록에 "아직 오늘 장이 시작되지 않았어요" 문구가 뜨는지
- 09:00~18:00 사이: 기존처럼 현재 세션까지 정상적으로 열리는지(회귀 확인)
- 18:00 이후: 36개 전부 열람 가능한지(회귀 확인)

## 상태
```
implementation: complete
verification: eslint(대상 3파일)+tsc passed, 브라우저 수동 확인 필요(장 시작 전 시간대)
commit: pending
next_task: -
```
