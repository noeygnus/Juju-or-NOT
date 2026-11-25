# Plan — 랭킹 목록/내 순위 + 유저 검색 (S15P21A401-166, 167)

브랜치: `feature/front/S15P21A401-166-ranking-list`
Jira: `S15P21A401-166` "[FE] 랭킹 목록 및 내 순위 페이지 구현", `S15P21A401-167` "[FE] 사용자 검색 랭킹 조회 구현" (둘 다 해야 할 일, Low). description 필드는 둘 다 다른 티켓 내용이 잘못 복사돼 있어 title + SOURCES.md 스토리 텍스트(#127~129) 기준으로 진행.

참고 이미지: `랭킹.png` (사용자 제공, Figma는 MCP 호출 제한으로 조회 못함). 왼쪽(랭킹 테이블+내 순위 고정행)=`#166`, 오른쪽 위(유저 검색)=`#167`, 오른쪽 아래(랭킹 변동 그래프)=`#168`(이번 스코프 아님).

## 목표
`/ranking` placeholder를 실제 페이지로 교체: 배너 → 2열(좌: 수익금액/수익률 탭 + 랭킹 테이블 + 내 순위 고정행 + 페이지네이션, 우: 유저 검색 + 결과 카드).

## 수정/신규 파일
- `ranking/api/investmentRanking.ts` 신규 (← `stock/api/investmentRanking.ts` 이동, 소유권 정정). `RankingItem`에 `totalAsset` 추가, mock 60여 명으로 확장(페이지네이션 확인용). `getCurrentNickname()`(localStorage, `ProfileMenu.tsx`와 동일 키/기본값)으로 "나" 항목을 실제 로그인 닉네임으로 목록에 포함. `getMyRanking(sort)`, `searchRanking(sort, query)` 추가
- `stock/api/investmentRanking.ts` 삭제, `stock/components/InvestmentRankingPreview.tsx` — import 경로만 수정
- `ranking/components/RankingTable.tsx`(+`.css`) 신규 — 탭(수익금액/수익률), 순위/닉네임/수익금액/수익률/보유자산 테이블(Top3 메달 아이콘), 페이지네이션(줄임표 방식, 페이지 많아질 걸 대비), 내 순위가 현재 페이지에 없으면 하단에 "..." + 고정행
- `ranking/components/RankingSearch.tsx`(+`.css`) 신규 — 검색창 + 결과 카드(닉네임/순위/수익금액/수익률/보유자산), 검색 전/결과없음 상태 처리
- `ranking/RankingPage.tsx` 교체, `ranking/RankingPage.css` 신규 — `StockBanner`+`MarketStatusMini` 재사용(말풍선 캐릭터는 에셋 없어 생략) → 2열 그리드. `sort` state를 페이지에서 관리해 테이블/검색 결과 둘 다 공유

## 이유
- 랭킹 데이터는 `ranking/` 도메인 소관인데 `stock/api/`에 있던 걸 바로잡음(`holdings`/`portfolio` 때와 동일 패턴)
- "나" 식별을 별도 mock 플래그가 아니라 실제 로그인 닉네임 기준으로 해야 헤더의 `ProfileMenu`와 일관됨
- `#166`+`#167`을 같이 하는 이유: 레퍼런스 이미지가 한 화면이고 사용자가 이번 브랜치 스코프로 확정

## 안 할 일
- 랭킹 변동 그래프(`#168`, lightweight-charts 라인차트) — 별도 Task
- 실제 로그인 인증 연동(지금도 localStorage 기반 mock 그대로)
- 검색 자동완성/다중 결과 목록 (이미지엔 결과 1건만 보임 — 정확히 일치하는 첫 번째 결과만 보여줌)

## 테스트 방법
- `pnpm check`
- `/ranking` 수동 확인: 탭 전환, 페이지네이션(줄임표 포함), 내 순위 고정행, 유저 검색(있음/없음 케이스)
- 회귀: `/stock` 메인의 `InvestmentRankingPreview` 정상 동작(import 경로만 바뀜)

## 상태
```
implementation: in-progress
verification: not-run
commit: n/a
next_task: 랭킹 변동 그래프(#168) 또는 사용자 결정
```
