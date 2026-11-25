# SOURCES — Jira / Notion / Figma 원본 스냅샷

외부 도구(Jira/Notion/Figma MCP)에 접근 못 하는 세션에서도 작업할 수 있도록, 실제 조회한 내용을 그대로 남겨둔다.
**주의**: 아래는 조회 시점(2026-09-09) 스냅샷이다. Status/설명이 바뀌었을 수 있으니, 중요한 결정 전에는 가능하면 재조회한다.

## Jira
사이트: `https://ssafy.atlassian.net` (cloudId `15a21def-11f5-4358-ab48-074194685963`), 프로젝트 키 `S15P21A401`.

### Epic
| 키 | 이름 |
|---|---|
| `S15P21A401-12` | 투자 |
| `S15P21A401-13` | 뉴스/투자정보 |
| `S15P21A401-14` | AI |
| `S15P21A401-15` | 랭킹/경쟁 |

### Story — Phase 1 (주식 메인)
- **[#107](https://ssafy.atlassian.net/browse/S15P21A401-107)** 현재 거래일과 시장 상태를 확인할 수 있다. — desc: "현재 진행 중인 거래일과 장 진행 상태를 사용자에게 표시한다." (AC 없음)
- **[#112](https://ssafy.atlassian.net/browse/S15P21A401-112)** 투자 가능한 자금을 확인할 수 있다. — desc: "현재 주식 매수에 사용할 수 있는 투자 가능 자금을 확인할 수 있도록 한다." (AC 없음)
- **[#108](https://ssafy.atlassian.net/browse/S15P21A401-108)** 종목 목록을 조회할 수 있다. — desc: "투자 가능한 종목 목록을 조회할 수 있도록 한다." (AC 없음)
- **[#109](https://ssafy.atlassian.net/browse/S15P21A401-109)** 실시간 종목 순위를 확인할 수 있다. — desc: "현재 시장 데이터에 따른 종목 순위를 실시간으로 확인할 수 있도록 한다." (AC 없음)

### Story — Phase 2 (종목)
- **[#110](https://ssafy.atlassian.net/browse/S15P21A401-110)** 종목 상세 정보를 조회할 수 있다. — "선택한 종목의 가격과 투자에 필요한 상세 정보를 조회할 수 있도록 한다."
- **[#111](https://ssafy.atlassian.net/browse/S15P21A401-111)** 종목의 주가 차트를 확인할 수 있다. — "선택한 종목의 시장 시점까지의 주가 흐름을 차트로 확인할 수 있도록 한다."
- **[#139](https://ssafy.atlassian.net/browse/S15P21A401-139)** 종목 현재가를 조회할 수 있다 — "Market Clock 기준 종목 현재 가격을 조회할 수 있도록 한다."
- **[#113](https://ssafy.atlassian.net/browse/S15P21A401-113)** 주식을 매수할 수 있다. — "투자 가능 자금과 현재가를 기준으로 원하는 종목의 주식을 매수할 수 있도록 한다."
- **[#114](https://ssafy.atlassian.net/browse/S15P21A401-114)** 보유한 주식을 매도할 수 있다. — "사용자가 보유 중인 종목을 현재 시장 가격을 기준으로 매도할 수 있도록 한다."

### Story — Phase 3 (자산)
- **[#115](https://ssafy.atlassian.net/browse/S15P21A401-115)** 보유 종목을 확인할 수 있다. — "현재 사용자가 보유한 종목과 수량을 확인할 수 있도록 한다."
- **[#116](https://ssafy.atlassian.net/browse/S15P21A401-116)** 보유 자산의 평가금액과 손익을 확인할 수 있다. — "현재 시장 가격을 기준으로 보유 자산의 평가금액과 평가손익을 확인할 수 있도록 한다."
- **[#117](https://ssafy.atlassian.net/browse/S15P21A401-117)** 장 마감 후 투자 결과를 확인할 수 있다. — "거래일 종료 시 확정된 투자 손익과 결과를 사용자에게 제공한다."
- **[#118](https://ssafy.atlassian.net/browse/S15P21A401-118)** 거래 내역을 확인할 수 있다. — "사용자가 자신의 주식 매수·매도 거래 내역을 확인할 수 있도록 한다."
- **[#133](https://ssafy.atlassian.net/browse/S15P21A401-133)** 일별 손익 캘린더를 확인할 수 있다 — desc 없음

### Story — Phase 4 (뉴스)
- **[#119](https://ssafy.atlassian.net/browse/S15P21A401-119)** 현재 시장 시점까지의 뉴스를 조회할 수 있다. — "현재 Market Clock 시점까지 공개된 뉴스 목록을 조회할 수 있도록 한다."
- **[#120](https://ssafy.atlassian.net/browse/S15P21A401-120)** 뉴스 상세 내용을 확인할 수 있다. — "선택한 뉴스의 상세 내용을 확인할 수 있도록 한다."
- **[#121](https://ssafy.atlassian.net/browse/S15P21A401-121)** 종목 관련 뉴스를 확인할 수 있다. — "특정 종목과 연관된 시장 뉴스를 확인할 수 있도록 한다."
- **[#122](https://ssafy.atlassian.net/browse/S15P21A401-122)** 모닝 브리핑을 확인할 수 있다. — "거래일 시작 시 해당 시점의 주요 시장 정보를 요약한 모닝 브리핑을 확인할 수 있도록 한다."
- **[#123](https://ssafy.atlassian.net/browse/S15P21A401-123)** 오후 브리핑을 확인할 수 있다. — "장 마감 전 해당 시점의 시장 흐름을 요약한 오후 브리핑을 확인할 수 있도록 한다."

### Story — Phase 5 (랭킹)
- **[#127](https://ssafy.atlassian.net/browse/S15P21A401-127)** 데일리 투자 랭킹 목록을 확인할 수 있다. — "거래일 기준 사용자들의 투자 성과 순위 목록을 확인할 수 있도록 한다."
- **[#128](https://ssafy.atlassian.net/browse/S15P21A401-128)** 자신의 현재 순위를 확인할 수 있다. — "전체 랭킹에서 사용자의 현재 순위를 확인할 수 있도록 한다."
- **[#129](https://ssafy.atlassian.net/browse/S15P21A401-129)** 다른 사용자의 투자 랭킹을 검색 및 조회할 수 있다. — "사용자 검색을 통해 다른 사용자의 투자 랭킹과 순위를 조회할 수 있도록 한다."
- **[#130](https://ssafy.atlassian.net/browse/S15P21A401-130)** 게임 순이익을 확인할 수 있다. — "랭킹 및 경쟁 정보에서 게임을 통해 얻은 순이익 정보를 확인할 수 있도록 한다."
- **[#131](https://ssafy.atlassian.net/browse/S15P21A401-131)** 마이페이지에서 자신의 랭킹을 확인할 수 있다. — "마이페이지에서 자신의 현재 투자 랭킹 정보를 확인할 수 있도록 한다."
- **[#132](https://ssafy.atlassian.net/browse/S15P21A401-132)** 자신의 순위 변동 그래프를 확인할 수 있다. — "거래일별 자신의 순위 변화를 그래프로 확인할 수 있도록 한다."

### Story — Phase 6 (챗봇, 2026-09-09 담당 범위 확정)
- **[#124](https://ssafy.atlassian.net/browse/S15P21A401-124)** 시장이나 종목에 대해 AI 챗봇에게 질문할 수 있다. — desc 없음
- **[#125](https://ssafy.atlassian.net/browse/S15P21A401-125)** 현재 시장 시점에 맞는 AI 챗봇 답변을 받을 수 있다. — desc 없음
- **[#126](https://ssafy.atlassian.net/browse/S15P21A401-126)** AI 챗봇 답변의 근거를 확인할 수 있다. — desc 없음

### Task 0
- **[#150](https://ssafy.atlassian.net/browse/S15P21A401-150)** [FE] 주식화면 공통 레이아웃 구현 — desc 없음. 생성 2026-09-09, 담당 장혜진, 상태 진행 중(조회 시점)

### 확인 필요 (미해결, Jira에 남아있는 상태)
- `/api/v1/rankings`, `/api/v1/news` 엔드포인트가 API 명세서에 중복 등록되어 있음 (Notion 문서 기준) — BE 확인 필요
- 백엔드에 AI 도메인 코드(챗봇 관련) 자체가 아직 없음 — Phase6도 더미 데이터로 진행 예정

## Notion
워크스페이스: SSAFY 15 관련. 아래 두 페이지가 이 작업의 근거 문서다.
- **["FE 하네스 엔지니어링 & MCP 개발환경 설계"](https://app.notion.com/p/3d5a5037c20c81a2954ed6038d15a462)** (page id `3d5a5037-c20c-81a2-954e-d6038d15a462`) — Phase/Task 분해 원본, MCP 아키텍처 계획, 1차 배포일 ~~2026-09-11~~(조회 시점 기준, **2026-09-10에 09-14로 연기됨** — 이 문서는 갱신 안 했을 수 있음) 명시. `PHASE.md`가 이 문서의 최신 반영본이므로, 최신 상태는 `PHASE.md`를 우선한다.
- **["Jira 컨벤션/자동화"](https://app.notion.com/p/5c0a5037c20c82a8811001c9887968f6)** (page id `5c0a5037-c20c-82a8-8110-01c9887968f6`) — 실제 커밋/브랜치/MR 컨벤션 원본. 요약: 브랜치명에 이슈 키 포함(`feature/front/S15P21A401-2-game-create` 형태), Task 제목엔 `[FE]`/`[BE]`/`[AI]`/`[INFRA]`/`[CMN]` 말머리, **MR 설명에 `Closes S15P21A401-123`을 적으면 MR merge 시 Jira가 자동으로 Done 처리**됨. (실제 git log 기준 커밋 프리픽스는 `[Front]`였음 — Notion 문서의 `[FE]`와 약간 다름, git log가 더 신뢰 가능한 소스)

## Figma
파일: `주주 될래말래` — fileKey `HOGjegknIZ5eK7YWrZCRd0`
- **주식 메인**: node `485:2789` — `https://www.figma.com/design/HOGjegknIZ5eK7YWrZCRd0/주주-될래말래?node-id=485-2789`
  - 구조: 노드 자체가 단일 이미지(`image 176`)로 플랫된 상태라 `get_design_context`(코드 추출)는 의미 없고, `get_screenshot`으로 시각 확인만 가능
  - 화면 구성(위→아래, 좌→우): 상단 공통 헤더(로고+nav 5탭+알림벨+프로필/잔액) → 일러스트 배너 → 시장상태바(날짜/장중뱃지/진행바 09:00~15:30/마감카운트다운) → 2단 그리드(내 자산 현황 카드+미니차트 / 실시간 주목 종목 테이블) → 2단(투자 랭킹 Top5 / 오늘의 시장 브리핑 카드) → 우하단 플로팅 챗봇 버튼
  - 다른 화면(종목 상세/자산/랭킹/뉴스)의 정확한 node-id는 아직 조회 안 함 — 필요 시점에 이 파일에 추가할 것
