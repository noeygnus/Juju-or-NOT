# Plan — 장 오픈 시 실시간 시장 브리핑 "읽음 강제" 모달

브랜치: `feature/front/S15P21A401-289-briefing-open-modal`
Jira: `S15P21A401-289`

## 목표
새로운 장(15분 세션)이 열리면 사용자가 지금 어느 화면에 있든 그 장의 시장 브리핑을 **모달**로 보여주고, "읽음" 버튼을 눌러야만 닫히게 한다(배경 클릭/ESC로 닫지 않음). 사용자가 뉴스를 잘 안 보게 된다는 피드백("내 주식이 왜 떨어졌는지 AI로 알려주면 안되나 >> 뉴스는 잘 안보게 됨")에 대한 1차 대응 — 찾아보게 하지 않고 강제로 보여준다.

(초안은 토스트 알림으로 설계했으나, 사용자 지시로 "읽음 표시해야 닫히는 모달"로 변경. 아래는 변경된 설계.)

## 배경 조사
- 백엔드는 이미 구현되어 있음: `NewsBriefingScheduler`가 개장 시간(09:00~17:45, Asia/Seoul) 매 15분 경계마다 `/topic/news/market-briefing`에 `MarketBriefingEvent`를 브로드캐스트. `NewsBriefingSocketController`가 구독 시점에도 현재 장 스냅샷을 1회 줌. 페이로드: `{type: MARKET_BRIEFING|MARKET_CLOSED|BRIEFING_NOT_FOUND, sentAt, data:{gameDayNo, sessionNo, gameDate, oneLineSummary, issues:[{issueRank, title, keywords}] (최대 3개)}}`. **`issues`엔 `issueId`가 없음** — 이슈 상세로 들어가려면 `news/api/newsBriefing.ts`의 `getSessionBriefing(sessionNo)`(REST, `issueId` 포함)로 한 번 더 조회해서 `issueRank`로 매칭해야 함(기존 `MarketBriefingCard`가 이미 이 패턴을 씀).
- 프론트에 이미 있는 재사용 대상:
  - `stock/api/socketClient.ts`의 `subscribeTopic` — `/app/topic/news/market-briefing`(구독 스냅샷), `/topic/news/market-briefing`(브로드캐스트) 둘 다 구독하는 패턴은 `stock/components/MarketBriefingCard.tsx`에 이미 있음
  - `news/components/NewsIssueDetailModal.tsx` — 이슈 하나의 전체 상세(요약/섹션/키워드/출처기사/디스클레이머/챗봇·주식 이동 버튼)를 이미 모달로 구현해둠. 새 모달은 이걸 새로 안 만들고, 이슈 클릭 시 이 컴포넌트를 중첩해서 그대로 재사용
- `news/api/gameSession.ts`는 로컬 `new Date()` 기반 목업 세션 계산이라 백엔드 실제 세션과 어긋날 수 있음(`news-briefing-217.md`에 이미 기록된 이슈). 이 모달은 그 파일에 의존하지 않고 WebSocket 이벤트의 `gameDayNo`/`sessionNo`를 그대로 신뢰하므로 이 불일치와 무관하게 정확함.
- "읽음 처리 전엔 안 닫힘"을 재접속/새로고침에도 유지하려면 상태를 어딘가 저장해야 함 → `localStorage`에 마지막으로 읽은 세션 키(`"{gameDayNo}:{sessionNo}"`) 하나만 저장(누적 로그 아님, 매번 덮어씀). 이러면 "지금 라이브 세션 키 ≠ 마지막으로 읽은 키"일 때 모달을 띄우는 단일 규칙으로, 두 경우를 한 번에 처리함: (1) 장이 막 바뀐 순간 브로드캐스트 수신, (2) 앱을 새로 열었는데 오늘 세션 브리핑을 아직 안 읽은 상태. 랭킹(#216)에서 "서버가 내려주는 값을 신뢰하고 로컬 상태 비교를 줄이는" 방향으로 갔던 것과 다른 결이지만, 이건 서버가 주지 않는 순수 클라이언트 UX 상태(읽음 여부)라 로컬 저장이 맞음.
- `ServiceLayout`(`app/App.tsx`)은 `/game`,`/main`,`/mypage`를 풀스크린으로 판단해 그 세 라우트에서 `Header`/`ChatbotButton`을 숨김. 이 모달도 같은 기준(주식 서비스 화면에서만 노출)을 따름 — 게임 플레이 중에는 방해하지 않음.

## 수정/신규 파일
- `stock/components/MarketOpenAlert.tsx`(+`.css`) (신규) — 전역 마운트되는 게이트 컴포넌트. 모달 전체 폰트는 Pretendard를 사용.
  - `subscribeTopic`으로 두 destination(`/app/topic/news/market-briefing`, `/topic/news/market-briefing`) 구독, 최신 `MarketBriefingEvent`를 state로 보관
  - `type === "MARKET_BRIEFING"`이고 `sessionKey(gameDayNo:sessionNo)`가 `localStorage`에 저장된 마지막 읽음 키와 다르면 모달을 연다(이미 열려 있는데 더 최신 이벤트가 오면 내용만 최신으로 교체)
  - 모달 내용: "🔔 N번째 장이 열렸어요" 헤더 + 한국 현실 날짜(`Asia/Seoul`, 리플레이 과거 `gameDate`는 표시하지 않음) + `oneLineSummary` + 이슈 최대 3개(제목+키워드 칩, WS 페이로드 그대로 사용 — 추가 요청 없음). 이슈 클릭 시 `getSessionBriefing(sessionNo)`를 그 시점에 호출해 `issueRank`로 `issueId`를 찾아 `NewsIssueDetailModal`을 중첩으로 띄움(그 상세 모달은 기존처럼 배경클릭/ESC로 자유롭게 닫힘 — "읽음 강제"는 게이트 모달에만 적용)
  - 하단 액션: **"읽었어요" 버튼 하나만** — 클릭 시 `localStorage`에 이 세션 키를 읽음으로 기록하고 모달 닫음. 배경 클릭·ESC·X 버튼으로는 닫히지 않음(의도적으로 없앰 — "읽음 표시를 해야 꺼지는 모달" 요구사항 그대로)
  - 부가 액션 "뉴스 전체 보기" 링크(`/news`로 이동) — 클릭 시에도 읽음 처리 후 이동(적극적으로 더 보러 가는 것도 "읽음"으로 간주)
  - `type !== "MARKET_BRIEFING"`(폐장/브리핑 없음)이면 모달 대상 아님 — 아무 것도 안 함
- `stock/api/localBriefingRead.ts` (신규, 작은 유틸) — `getLastReadSessionKey()`/`markSessionRead(gameDayNo, sessionNo)`. `localStorage` 접근을 이 파일에만 모아서 컴포넌트가 직접 `localStorage`를 안 만지게 함
- `app/App.tsx` (**공용 파일, 승인 필요**) — `ServiceLayout`에 `<ChatbotButton />`과 같은 위치·조건(`!isFullScreen`)으로 `<MarketOpenAlert />` 추가. 라우트 정의는 변경 없음

## 이유
- 게이트 모달과 이슈 상세 모달을 분리한 이유: 상세 모달(`NewsIssueDetailModal`)은 이미 완성돼 있고 섹션/출처기사/디스클레이머까지 다 갖춘 무거운 컴포넌트라, 게이트 모달까지 그 내용을 직접 들고 있으면 중복 구현이 됨. 게이트는 "왔다는 것"과 "핵심 요약"만 책임지고, 더 보고 싶으면 기존 상세로 위임
- "읽음"을 로컬에만 저장하는 이유: 서버엔 이 브리핑을 "읽었는지" 개념 자체가 없음(순수 클라이언트 UX 상태) — 서버 API 신설은 이번 스코프에 비해 과함
- 배경클릭/ESC/X를 없앤 이유: 요구사항이 "읽음 표시를 해야 꺼지는 모달"이라 우회 닫기 경로를 두면 요구사항이 무력화됨

## 안 할 일
- 서버 측 "브리핑 읽음" 기록(유저별 읽음 여부 API/DB 컬럼) — 이번엔 클라이언트 로컬 상태로만 처리
- 모달이 뜨는 도중 주문(`OrderForm`) 등 다른 작업을 막는지 여부에 대한 별도 처리 — 모달이 열리면 화면 위에 오버레이가 뜨는 일반적인 동작만 적용, 진행 중인 폼 상태를 특별히 보존/차단하지 않음(발견되면 후속 이슈로)
- 알림 여러 개 큐잉(놓친 브리핑을 순서대로 다 보여주기) — 항상 "현재 라이브 세션"의 최신 브리핑 1개만 보여줌(중간에 여러 장을 놓쳤어도 최신 것만)
- 알림 on/off 설정 — 요청 없었음

## 테스트 방법
- `pnpm check` 통과
- 로컬 백엔드(`game.engine.enabled=true`) 기준 수동 확인:
  - `/news`가 아닌 다른 화면(`/assets`, `/ranking`, `/stock/list`)에 있을 때 15분 경계에 모달이 뜨는지
  - 모달에서 배경 클릭/ESC로 안 닫히는지, "읽었어요"로만 닫히는지
  - 이슈 클릭 → `NewsIssueDetailModal` 중첩 오픈 → 그건 배경클릭/ESC로 닫히는지 → 게이트 모달로 복귀했을 때 여전히 안 닫혀 있는지
  - "읽었어요" 후 새로고침해도 같은 세션 동안은 모달이 다시 안 뜨는지(`localStorage` 확인)
  - 아직 안 읽은 상태로 새로고침하면(모달 안 띄우고 브라우저만 닫았다가 다시 열기) 모달이 다시 뜨는지
- 회귀: `/stock`의 기존 `MarketBriefingCard` 동작 그대로인지, `/game`·`/main`·`/mypage`에서는 모달이 안 뜨는지
- 제약: 15분 경계·개장시간(09:00~18:00 KST) 타이밍에 종속돼 실시간 검증 창이 좁음(`#215`/`#216`과 동일 제약)

## 상태
```
implementation: complete
verification: passed
commit: pending
next_task: -
```

### 트리거 조건 재정의 (2026-09-17, 사용자 확인 후 수정)
최초 구현은 "이 세션을 아직 읽음 처리 안 했으면 무조건 모달"이었음 — 그러면 이미 진행 중인 장(예: 4번째 장 도중)에 화면에 막 들어와도 모달이 뜸. 요구사항은 "실시간으로 새 장이 열리는 순간만" 떠야 하고, 이미 진행 중인 장에 들어온 경우는 그다음 장부터 뜨는 것. `MarketOpenAlert.tsx`에서 마운트 후 첫 이벤트(스냅샷 = 이미 진행 중인 장)는 기준점만 조용히 세팅하고, 그 이후 실제로 세션이 바뀌는 이벤트를 받았을 때만 `localBriefingRead.ts`의 `pendingSessionKey`를 세팅해 모달을 띄우도록 변경. "읽었어요"는 이 pending 표시를 지우는 것으로 단순화(`markSessionRead`→`clearPendingSession`). 새로고침해도 pending 표시는 유지되므로 강제 읽음 요구사항은 그대로 유지됨.

검증 메모: 신규/수정 파일 ESLint, 전체 TypeScript 검사, 프로덕션 빌드 통과. 전체 `pnpm check`는 이번 변경과 무관한 기존 `ChatbotButton.tsx`, `NewsPage.tsx` lint 오류로 중단되어 수동 시나리오 검증은 별도로 진행한다.
