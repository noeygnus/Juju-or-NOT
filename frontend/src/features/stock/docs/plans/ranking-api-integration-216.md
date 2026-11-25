# Plan — 랭킹 목록/내 순위/유저 검색/순위 변동 그래프 실 API 연동 (S15P21A401-216)

브랜치: `feature/front/S15P21A401-216-ranking-api-integration`
Jira: `S15P21A401-216` "[FE] 랭킹 목록/내 순위/유저 검색/순위 변동 그래프 실 API 연동"

참고: `#215`(종목/자산 API 연동) 진행 중 백엔드에 `domain/ranking/controller/RankingController.java`가 이미 구현돼 있는 걸 확인함. `#166`/`#167`(랭킹 목록/검색)은 이미 머지됐지만 100% mock이라 이번에 실 연동으로 교체.

## 목표
`ranking/` 도메인의 mock(`investmentRanking.ts`, `rankingTrend.ts`)을 백엔드 실 API로 교체.
- 랭킹 목록 + 내 순위: `GET /api/v1/rankings?type=PROFIT|RETURN_RATE&nickname=&page=&size=`
- 랭킹 변동 그래프: `GET /api/v1/rankings/me/history?type=PROFIT|RETURN_RATE&period=7D|30D`

## 배경 조사
- 응답 `RankingItemResponse`: `rank, characterId, nickname, profit, returnRate` — **`totalAsset`(보유자산) 필드가 없음**. `#215`에서 겪은 것과 같은 "지갑/자산 API 없음" 패턴. `RankingTable`/`RankingSearch`의 "보유 자산" 컬럼은 제거.
- `myRanking`이 응답에 항상 포함됨(현재 페이지 포함 여부 무관, 스냅샷에 없으면 null) → 지금처럼 전체 리스트를 프론트에서 fetch-all 해서 `localStorage` 닉네임과 비교하는 방식(`getCurrentNickname()`)이 필요 없어짐. 서버가 인증 토큰으로 "나"를 판정해서 내려주므로 그대로 신뢰
- 페이지네이션이 서버 사이드(`page`/`size`)로 바뀜 → 지금처럼 전체(약 61명)를 한 번에 받아 클라이언트에서 슬라이스하던 방식에서, 실제로 페이지당 요청하는 방식으로 `RankingTable` 로직 변경 필요
- `nickname` 검색 파라미터가 완전일치인지 부분일치인지 API 문서에 명시 안 됨 → 목록 응답의 첫 번째 결과를 사용(기존 mock과 동일한 "정확히 일치하는 첫 결과만" 가정 유지), size=1로 요청
- `characterId`가 내려오지만 이번 스코프에서는 아바타 이미지 매핑까지는 안 함(기존처럼 닉네임 첫 글자 아바타 유지) — 필요하면 후속 작업
- 인증/응답 포맷은 `#215`에서 만든 `stock/api/httpClient.ts` 그대로 재사용 (`ranking/`이 `stock/`의 공용 유틸을 가져다 쓰는 건 STRUCTURE.md 기준으로도 허용된 패턴, `assets/`도 이미 그렇게 함)

## 수정/신규 파일
- `ranking/api/investmentRanking.ts` — 전면 교체
  - `getInvestmentRanking(sort, page, size=7)`: `{ items, myRanking, totalPages, totalElements }` 반환 (서버 페이징)
  - `searchRanking(sort, nickname)`: 목록 API에 `nickname` 파라미터로 호출, 첫 결과 하나만 반환(`RankingItem | null`)
  - `getCurrentNickname()`, `getMyRanking()` 삭제 (서버의 `myRanking`으로 대체)
  - `RankingItem`에서 `totalAsset` 제거
- `ranking/api/rankingTrend.ts` — `getMyRankingTrend(sort, period="7D")`이 `/rankings/me/history` 호출하도록 교체. `RankingTrendPoint` 모양(`{date, rank}`)은 백엔드와 이미 동일해서 매핑만 하면 됨
- `ranking/components/RankingTable.tsx` — 클라이언트 fetch-all+slice 방식 → 페이지 변경 시마다 서버에 재요청하는 방식으로 변경. "내 순위 고정행"은 서버가 준 `myRanking`이 현재 페이지의 `rankings`에 없으면 마지막 행을 대체. "보유 자산" 컬럼 제거
- `ranking/components/RankingSearch.tsx` — `searchRanking` 반환 타입 변경(`RankingItem[]` → `RankingItem | null`)에 맞춰 로직 단순화. "보유 자산" 통계 제거
- `ranking/components/RankingTrendChart.tsx` — API 호출부만 교체(타입 호환되어 나머지 로직 그대로)
- `ranking/RankingPage.tsx` — 변경 없음(그대로 `sort` state 관리)
- `stock/components/InvestmentRankingPreview.tsx` — `getInvestmentRanking` 반환 타입 변경에 맞춰 수정. 겸사겸사 `size=5`로 요청해서 Top5만 받도록 수정(지금은 전체를 그대로 렌더링하는 버그가 있었음 — `StockRankingPreview`에 있던 것과 같은 패턴, `PHASE.md`에 기록된 적은 없지만 동일 성격의 버그)

## 이유
- `#215`와 동일한 이유: 배포 당일, 실 데이터로 동작하는 게 우선
- 서버가 `myRanking`을 직접 계산해 내려주므로, 클라이언트가 전체 목록을 받아 로컬 닉네임과 비교하던 기존 방식보다 정확하고 트래픽도 적음(page당 size개만 요청)

## 안 할 일
- 캐릭터 아바타 이미지 표시(`characterId` 활용) — 데이터는 받아오되 이번엔 UI에 반영 안 함
- 랭킹 스냅샷 갱신 주기("1시간마다 갱신" 안내 문구) 실제 검증 — 문구는 그대로 유지
- "게임으로 번 코인 순위" 등 `RankingType` 확장 여지(백엔드 주석에 명시된 범위 외) 대응

## 테스트 방법
- `pnpm check` 통과
- 로컬 백엔드로 `/ranking` 확인: 탭 전환(수익금액/수익률), 페이지네이션, 내 순위 고정행(현재 페이지에 없을 때), 유저 검색(있음/없음), 순위 변동 그래프(7일)
- 회귀: `/stock` 메인의 `InvestmentRankingPreview`(`ranking/api/investmentRanking.ts`를 이미 가져다 쓰고 있음 — 반환 타입 바뀌므로 같이 확인 필요)

## 상태
```
implementation: complete
verification: passed (로컬 백엔드 기준, /ranking 목록·검색·변동그래프·페이지네이션·내 순위 고정행 확인)
commit: pending
next_task: -
```

`pnpm lint`/`pnpm typecheck`/`pnpm build-nolog` 모두 통과(typecheck의 `GameScene.ts` 에러 4건은 무관한 기존 실패). 랭킹 스냅샷은 `RankingSnapshotScheduler`가 앱 기동 시 즉시 1회 생성해서 게임 장 운영시간과 무관하게 조회 가능했음(`#215`의 종목 상세와 다른 점).

### 추가 UX 폴리싱 (사용자 요청, 실 연동 확인 후)
- `RankingTrendChart`: TradingView attribution 로고 끄기(`StockDetailPanel` 캔들차트도 동일 적용), y축(순위) 범위를 전체 참가자 기준(1위~`totalElements`)으로 고정(`setAutoScale(false)` + `setVisibleRange`), x축 날짜를 `MM/DD`로 포맷, 제목 옆 `!` 아이콘 hover 시 "장 마감시간(18:00) 기준" 말풍선 툴팁 추가, 축 선/텍스트 색상을 더 진하게 조정
