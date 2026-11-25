# Plan — 랭킹 위젯 실시간 기준 반영 및 정렬 수정 (S15P21A401-300)

브랜치: `feature/front/S15P21A401-300-ranking-realtime` (아직 미생성 — 사용자가 직접 생성)
Jira: `S15P21A401-300` "[FE] 랭킹 위젯 실시간 기준 반영 및 정렬 수정" (설명/AC 없음, 담당자 요청으로 아래 3가지 범위 확정)

## 목표
1. 랭킹(투자 랭킹 위젯 `/stock`, 랭킹 페이지 `/ranking`)에 **실시간 갱신**을 반영한다 — 지금은 `scheduleHourlyRefresh`로 REST만 폴링(백엔드 DB 스냅샷은 15분 주기)하는데, 백엔드에 이미 떠 있는 실시간 WS 브로드캐스트(`/topic/rankings/return-rate`, 장중 1분 주기, 인메모리 재계산이라 현재가 반영)를 구독해 더 자주/신선하게 반영한다.
2. `InvestmentRankingPreview`(투자 랭킹 위젯, `/stock`) 테이블의 컬럼 비율이 "수익률" 탭에서 깨지는 문제를 고친다.
3. 손익 0원(=사실상 미거래로 추정)인 유저를 랭킹 목록/내 순위에서 숨긴다.

## 배경 조사
- **백엔드에 이미 실시간 랭킹 채널이 있음**: `RankingRealtimeScheduler`(`backend/.../ranking/scheduler/RankingRealtimeScheduler.java`)가 장중(`gameClock.isOpen()`)에만 1분(`ranking.realtime.push-interval-ms`, 기본 60000ms) 주기로 `RankingRealtimeBroadcaster.broadcast()`를 호출해 `/topic/rankings/return-rate`로 **전체 보드**(손익/수익률 두 순위를 한 아이템에 함께 담아서)를 통째로 push함. 폐장 중엔 발행 안 함(직전 값 유지). DTO: `RankingBroadcastResponse{ asOf, rankings: [{characterId, nickname, profit, returnRate, profitRank, returnRateRank}] }`. 이 DTO 주석에 "프론트는 이 목록으로 페이징·닉네임 검색·내 순위를 클라이언트에서 파생한다. 최초 진입/새로고침은 REST로 조회"라고 명시돼 있어 설계 의도가 명확함.
- 기존 15분 주기 DB 스냅샷(`RankingSnapshotScheduler`, cron `0 0/15 * * * *`)은 REST 초기 로드/이력용으로 그대로 유지됨 — FE의 `scheduleHourlyRefresh.ts` 주석("정시에만 갱신")은 지금 보니 부정확함(실제론 15분 주기). 이번 작업에서 실시간 WS를 주 데이터소스로 쓰게 되므로 이 주석/네이밍 오류는 손 안 대고 넘어가되, 발견 사항으로만 기록.
- **`RankingItem`에 두 순위(`profitRank`/`returnRateRank`)가 동시에 오므로, 실시간 구독은 `sort` 탭과 무관하게 1번만 구독**하고, 탭 전환 시 로컬에서 원하는 순위 필드로 재정렬만 하면 됨(REST 재요청 불필요 — 탭 전환이 즉시 반응하는 부수효과).
- **컬럼 비율 버그 확인**: `InvestmentRankingPreview.tsx`가 `sort === "amount"`일 때만 `investment-ranking-preview__table--split` 클래스(= `table-layout:fixed` + 2/3번째 컬럼 50%/50%)를 붙임. `sort === "rate"`일 때는 이 클래스가 빠져서 테이블이 auto layout으로 렌더링되고, 탭을 바꿀 때마다 컬럼 폭이 눈에 띄게 바뀜. 반면 `/ranking` 페이지의 `RankingTable.tsx`는 `<colgroup>` + `table-layout:fixed`(`ranking-table__table--balanced`)를 탭과 무관하게 항상 적용하고 있어 이미 정상 — 이번 컬럼 비율 수정은 **`InvestmentRankingPreview`에만 필요**.
- **0원 필터 재검토**: `PHASE.md`엔 "무거래 유저 제외"가 "손익 0 = 미거래 vs 손익 0 = 손실0 거래를 구분 못 해 백엔드 필드 필요"로 보류돼 있었는데, 이번엔 사용자가 그 구분 없이 **`profit === 0`을 그대로 미거래로 간주해 숨기라고 명시적으로 재확인**함 — 백엔드 필드 대기 없이 FE에서 바로 진행.
- **0원 필터를 어디서 할지**: `investmentRanking.ts`의 `fetchRankings()`(REST 매핑 공통 지점) 하나에서 `items`/`myRanking` 둘 다 필터링 → `getInvestmentRanking`/`getAllInvestmentRankings`/`searchRanking` 전부 자동 적용. 이 함수는 `RankingTable`/`InvestmentRankingPreview`/`RankingSearch`/`RankingTrendChart`(자기 순위 라인) 외에 **다른 팀원 파일인 `profile/pages/ProfilePage.tsx:100`**(`getInvestmentRanking("amount", 0, 1)`으로 내 순위만 조회)에서도 쓰임 — 이 필터가 적용되면 손익 0원인 유저는 마이페이지의 "내 랭킹" 표시도 `null`이 됨(타입은 이미 `RankingItem | null`이라 별도 코드 수정 불필요, 동작만 바뀜). 실시간 WS 경로도 같은 기준(`profit !== 0`)으로 별도 필터링해서 REST/WS 어느 쪽이 반영되든 동일하게 숨겨지게 함.
- **`InvestmentRankingPreview`는 REST에서 `size=5`만 요청**하는데, 필터링 후 5명이 안 채워질 수 있어(0원 유저가 상위에 섞여 있으면) `size`를 넉넉히(20) 받아와서 필터 후 클라이언트에서 상위 5명만 자르도록 바꿈. `RankingTable`은 이미 `getAllInvestmentRankings`(전체 조회 후 클라이언트 페이징)라 영향 없음.

## 수정 파일
### `ranking/api/investmentRanking.ts`
- `fetchRankings()` 매핑 직후 `items`/`myRanking`에 `profit !== 0` 필터 적용(공용 지점, 아래 전부에 자동 반영)
- 실시간 브로드캐스트용 타입(`RankingRealtimeItemDto`, `RankingBoardItem` — `profitRank`/`returnRateRank` 포함) + `subscribeRealtimeRanking(onUpdate)` 신규 export. `../../stock/api/socketClient`의 `subscribeTopic`을 재사용(이미 `stock`↔`ranking` 상호 참조가 있는 코드베이스라 방향 문제 없음). `/topic/rankings/return-rate` 구독, 메시지 수신 시 `profit !== 0` 필터 후 콜백에 전체 보드 전달
- 보드를 특정 `sort` 기준으로 정렬/변환하는 순수 함수 `sortBoard(board, sort): RankingItem[]` 추가(둘 다 필요: `RankingTable`, `InvestmentRankingPreview`가 공유)

### `ranking/components/RankingTable.tsx`
- 기존 REST 폴링(`scheduleHourlyRefresh` + `getAllInvestmentRankings`)은 그대로 두되(오프장/WS 미수신 시 fallback + 최초 `myRanking` 닉네임 확보용), `subscribeRealtimeRanking`을 마운트 시 1회 구독해 최신 보드를 별도 state로 보관
- 표시용 `items`/`myRanking`/`updatedAt`은 "보드가 있으면 보드에서 파생(`sortBoard` + 닉네임 매칭), 없으면 REST 결과" 우선순위로 계산 — 탭 전환은 보드가 있으면 REST 재요청 없이 즉시 반영됨

### `stock/components/InvestmentRankingPreview.tsx`
- `getInvestmentRanking(sort, 0, 5)` → `size=20`으로 변경 후 필터 결과 상위 5개만 슬라이스
- `RankingTable`과 동일하게 `subscribeRealtimeRanking` 구독 + 보드 우선 파생 로직 추가
- `sort === "amount"`일 때만 붙던 `investment-ranking-preview__table--split` 클래스 조건 제거 — 항상 적용

### `stock/components/InvestmentRankingPreview.css`
- `investment-ranking-preview__table--split` 관련 규칙을 탭 조건 없이 항상 적용되는 기본 컬럼 비율 규칙으로 교체(`<colgroup>` 방식으로 순위/닉네임/지표 폭 고정 — `RankingTable.css`의 12%/52%/36%와 동일 비율로 통일)

## 이유
- REST를 완전히 안 걷어내고 fallback으로 남기는 이유: WS는 장중에만 push되고(폐장 중엔 무음), 최초 진입 시 "내 닉네임"을 알아야 보드에서 내 순위를 찾을 수 있어 REST 최초 조회가 여전히 필요함(백엔드 DTO 주석에도 명시된 설계)
- 0원 필터를 `fetchRankings()` 한 곳에만 넣는 이유: `RankingSearch`/`RankingTrendChart`/`ProfilePage`까지 소비처가 여러 곳이라 각자 필터링하면 빠뜨리기 쉬움 — 공용 매핑 지점에서 한 번에 처리
- `InvestmentRankingPreview` 컬럼 비율만 고치는 이유: `RankingTable`은 이미 `<colgroup>`+`table-layout:fixed`를 탭과 무관하게 걸어둬서 재현되는 버그가 없음(코드로 확인)

## 안 할 일
- `RankingSearch.tsx`는 이번에 로직 변경 없음(내부적으로 이미 `fetchRankings()`를 거치므로 0원 필터는 자동 적용되지만, 실시간 WS 연동은 안 함 — 검색은 그때그때 REST 조회로 충분)
- 백엔드 `RankingSnapshotScheduler`/`scheduleHourlyRefresh.ts`의 "15분인데 주석은 정시/시간 단위로 되어 있다" 불일치 수정 — 이번 스코프 아님, 발견 사항으로만 기록
- 무거래/거래 여부를 구분하는 백엔드 필드 요청 — 이번엔 `profit === 0` 근사치로 충분하다고 확인받았으므로 불필요

## 테스트 방법
- `pnpm check` 통과
- 장중 시간대(백엔드 `game.engine.enabled=true`)에 `/stock`, `/ranking` 양쪽에서 1분 내 랭킹 숫자가 실제로 갱신되는지 확인(네트워크 탭에서 `/topic/rankings/return-rate` STOMP 프레임 수신 확인)
- 장 마감 상태에서 REST fallback으로 정상 표시되는지 확인(WS 메시지가 안 와도 깨지지 않아야 함)
- `/stock` 위젯에서 "수익 금액"/"수익률" 탭을 오갈 때 컬럼 폭이 안 흔들리는지 확인
- 손익 0원인 테스트 계정이 있다면 목록/내 순위 카드 어디에도 안 뜨는지 확인
- `/ranking`에서 탭 전환 시(WS 보드 있는 상태) REST 재요청 없이 즉시 재정렬되는지(네트워크 탭으로 확인)

## 구현 중 변경/발견된 부분 (Plan 대비)
- `myNicknameRef`(useRef)로 설계했으나, 이 값이 실제로 JSX 렌더 결과(`myRanking`)에 쓰이는 값이라 `react-hooks/refs` lint 규칙("렌더 중 ref 접근 금지")에 걸림 — `useState`로 변경
- `scheduleHourlyRefresh.ts` 주석이 실제 백엔드 cron(15분)과 달리 "정시 갱신"이라 적혀있는 걸 발견했지만, 이번 스코프(안 할 일에 이미 기재)라 손 안 댐

## 상태
```
implementation: complete
verification: eslint/tsc --noEmit/build-nolog 통과, 브라우저 자동화 도구가 이 세션에 없어 수동 확인 못 함(PROGRESS.md의 "남은 작업" 참고)
commit: pending
next_task: -
```
