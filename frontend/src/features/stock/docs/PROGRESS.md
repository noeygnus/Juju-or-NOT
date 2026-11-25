# PROGRESS — 주식 도메인 (S15P21A401 FE)

Task별 완료 기록. 최신이 위로.

---

## 챗봇 API 연동 (S15P21A401-335)
- 상태: `implementation: complete / verification: eslint+tsc+build-nolog passed (baseline 6건 무관 에러 제외 신규 에러 없음), 브라우저 수동 확인 필요 / commit: pending`
- 브랜치: `feature/front/S15P21A401-335-chatbot-api`
- Plan: `docs/plans/chatbot-api-335.md`

### 구현 내용
- Notion API 명세서(도메인=chatbot) 5개 페이지를 직접 조회해서 계약 확인. 특히 `/user/queue/chat` 페이지에 백엔드가 남겨둔 "프론트 구현 가이드"(파일/함수명까지 명시)를 그대로 기반 삼음
- `stock/api/socketClient.ts`: `publish(destination, body)` 신규 — 연결 전이면 큐잉했다가 `onConnect`에서 흘려보냄(`pendingPublishes`)
- `chatbot/api/chatbot.ts` 전면 재작성(mock `QA_TEMPLATES`/`askChatbot`/`getSeedHistory` 삭제): `sendChatMessage`(SEND `/app/chat`, `requestId` 생성/재사용), `subscribeChatResponses`(SUBSCRIBE `/user/queue/chat`), `getConversations`/`getConversationMessages`/`deleteConversation`/`deleteAllConversations`(REST)
- `chatbot/ChatbotPanel.tsx` 상태 머신 재작성: 마운트 시 대화 목록 로드 + 가장 최근 대화 자동 오픈, 질문 전송 시 낙관적 USER 메시지 → `START`(신규 대화면 `conversationId` 저장) → `DONE`(답변 교체)/`ERROR`(에러 토스트 + "다시 시도" 버튼, 같은 `requestId` 재사용), 로그인 세션 없으면 전송 차단
- `chatbot/ChatbotButton.tsx`: 하드코딩돼 있던 `disabled={true}` 제거(사용자 승인) — 이제 직접 클릭으로 챗봇을 열 수 있음
- Notion엔 "개별 삭제" API가 명세돼 있는데 기존 UI엔 그 버튼이 없어서, "최근 대화" 각 항목에 작은 삭제(×) 버튼을 새로 추가해서 실제로 연결함

### 테스트 결과
- `pnpm typecheck`, `pnpm lint`, `pnpm build-nolog` 통과. 이 세션에서 건드리지 않은 파일의 기존 baseline 에러(6건/3건)만 있고 신규 에러 없음
- **브라우저 수동 확인은 못 함** — 이 세션에 브라우저 자동화 도구 없음

### 남은 작업 / 다음 Task
- 실제 로그인 상태에서 질문 전송 → START(로딩) → DONE(답변) 표시, 출처 있음/없음 케이스 확인
- 새 대화 첫 질문 → 응답의 `conversationId`가 다음 질문에도 실리는지, "최근 대화" 목록에 새로 뜨는지
- 동일 질문 연타(멱등) 시 답변 중복 안 생기는지
- 서버 에러(`type:"ERROR"`) 발생 시 에러 토스트 + "다시 시도" 버튼으로 같은 요청 재전송되는지
- 로그아웃 상태에서 전송 시도 시 막히고 안내 뜨는지
- 개별/전체 삭제가 실제 지워지고 목록에 반영되는지
- `ChatbotButton` 직접 클릭 진입 확인(다른 화면에서 이동해도 중복 마운트 없는지)

---

## 예약 주문 취소 (S15P21A401-329)
- 상태: `implementation: complete / verification: eslint+tsc+build-nolog passed (baseline 6건 무관 에러 제외 신규 에러 없음), 브라우저 수동 확인 필요 / commit: pending`
- 브랜치: `feature/front/S15P21A401-329-pending-order-cancel`
- Plan: `docs/plans/pending-order-cancel-329.md`

### 구현 내용
- `stock/api/orders.ts`: `cancelOrder(orderId)` 신규 (`DELETE /api/v1/orders/{orderId}`, 멱등)
- `stock/components/CancelOrderConfirmModal.tsx`(+`.css`) 신규 — 코드베이스에 기존 confirm 모달 컨벤션이 없어서 새로 만듦. `NewsIssueDetailModal`의 오버레이/패널 구조(오버레이 클릭 시 닫힘, 패널 클릭은 전파 차단, `role="dialog"`)를 참고. 사용자 결정으로 네이티브 `window.confirm` 대신 커스텀 UI로 진행
- `StockListTable.tsx`: "미체결" 탭에 "취소" 컬럼 추가. 취소 버튼 → 확인 모달 → 확정 시 `cancelOrder()` 호출 → 성공하면 `pendingOrders`에서 로컬로 즉시 제거(재조회 안 기다림) + 성공 토스트, 실패하면 `ApiError.message` 또는 기본 문구로 에러 토스트(`#327`의 기존 에러 처리 컨벤션과 동일)

### 테스트 결과
- `pnpm typecheck`, `pnpm lint`, `pnpm build-nolog` 통과. lint/tsc는 이 세션에서 건드리지 않은 파일의 기존 baseline 에러(6건/3건)만 있고 신규 에러 없음
- **브라우저 수동 확인은 못 함** — 이 세션에 브라우저 자동화 도구 없음

### 남은 작업 / 다음 Task
- 장중에 실제로 예약 접수 → 미체결 탭에서 취소 → 모달 확인 → 목록에서 빠지고 성공 토스트 뜨는지 확인
- 취소 실패 케이스(이미 체결된 주문 등) 에러 토스트 확인
- 예약 매수/매도 관련 Task(`#327`/`#330`/`#329`) 3개 모두 구현 완료 — 확인 끝나면 `/commit`, `/mr`로 마무리

---

## 내 미체결 예약 주문 목록 (S15P21A401-330)
- 상태: `implementation: complete / verification: eslint+tsc+build-nolog passed (baseline 6건 무관 에러 제외 신규 에러 없음), 브라우저 수동 확인 필요 / commit: pending`
- 브랜치: `feature/front/S15P21A401-330-pending-order-list`
- Plan: `docs/plans/pending-order-list-330.md`

### 구현 내용
- `stock/api/orders.ts`: `PendingOrder` 타입 + `getPendingOrders()` 신규(`GET /api/v1/orders/pending`). 백엔드 `orderType`은 항상 `"LIMIT"`이라 응답 매핑에서 제외
- `stock/components/StockListTable.tsx`: `ListTab`에 `"pending"`(미체결) 탭 추가. 컬럼은 종목명(`allItems`에서 `stockId`로 조인)·구분(매수=`is-up`/매도=`is-down`, `TransactionsTable` 컨벤션과 동일)·수량·지정가·접수시각·마감시각(`Asia/Seoul` `HH:mm`). 종목명 검색·컬럼 클릭 정렬·기존 페이지네이션(10개/페이지) 재사용
- 갱신 트리거: 마운트 시 최초 조회 + `subscribeOrderResults`(FILLED 시 재조회) + `subscribePortfolioUpdates`(취소/만료 시 재조회) 구독은 탭과 무관하게 항상 등록(기존 "보유 종목" 구독과 동일 lifecycle)

### 배경 조사로 발견한 것 (기존 `#327` 문서와 실제 코드가 다름)
- `#327` Plan/PROGRESS엔 "지정가 접수 시 `/queue/portfolio` push 온다"고 적혀 있었는데, 백엔드 `OrderService.placeOrder()`엔 그 publish 호출이 없음 — 실제로는 **체결/취소/만료** 시점에만 옴(`OrderController.cancelOrder`, `OrderSettlementListener`, `LimitOrderExpiryScheduler`, `LimitOrderMatcher`에서만 발행). 신규 예약 접수 자체엔 어떤 WS 이벤트도 안 옴

### 확인했지만 이번엔 손 안 댄 것 → 백엔드 요청으로 최종 결정(2026-09-22)
- **"미체결" 탭을 이미 열어둔 상태에서 새 예약을 접수해도 목록이 즉시 갱신되지 않음**(신규 접수 시 WS 이벤트가 안 오는 갭 때문). FE 단독 우회(폴링/`OrderForm`→`StockListTable` prop 연결) 대신, 백엔드에 `OrderService.placeOrder()`의 LIMIT 분기에도 취소/체결/만료와 동일하게 `portfolioRealtimePublisher.publish(userId)`를 추가해달라고 요청함(요청 발송 완료, 반영 대기 중). 반영되면 FE는 추가 코드 없이 이미 구독 중인 `subscribePortfolioUpdates()`로 자동 처리됨. 반영 전까진 탭 재진입 시에만 최신화

### 테스트 결과
- `pnpm typecheck`, `pnpm lint`, `pnpm build-nolog` 통과. lint/tsc는 이 세션에서 건드리지 않은 파일의 기존 baseline 에러(6건/3건)만 있고 신규 에러 없음
- **브라우저 수동 확인은 못 함** — 이 세션에 브라우저 자동화 도구 없음

### 남은 작업 / 다음 Task
- 백엔드가 `placeOrder()` portfolio push 요청 반영했는지 확인
- next_task: `S15P21A401-329`(예약 취소 기능) — 위 확인 + 브라우저 수동 확인 끝나면 착수
- 브라우저에서 직접 확인 필요: 장중 지정가 예약 접수 후 미체결 탭에 표시되는지(백엔드 반영 후엔 탭 열어둔 채로도 즉시 표시되는지), 체결 시 목록에서 빠지는지, 만료(18:00 이후, 최대 60초 지연) 시 목록에서 빠지는지, 종목명 검색/정렬 동작

---

## 예약(지정가) 매수/매도 주문 접수 마무리 (S15P21A401-327)
- 상태: `implementation: complete / verification: eslint 기존 baseline 6건 외 신규 에러 없음, tsc/build-nolog passed, 브라우저 수동 확인 필요 / commit: pending`
- 브랜치: `feature/front/S15P21A401-327-limit-order`
- Plan: `docs/plans/limit-order-327.md`

### 이번 세션 추가 변경 (Plan 구현 이후 사용자 요청으로 추가)
- `OrderForm.tsx`: 지정가 입력창 `type="number"` → `type="text"` + `inputMode="numeric"`, `toLocaleString()`로 콤마 표시 + 입력 시 숫자만 파싱
- `StockDetailPanel.tsx`: `<OrderForm key={stockId} .../>` — 종목 전환 시 지정가/수량/주문유형이 새 종목 기준으로 리셋되도록 함(`PHASE.md` "확인 필요" 버그 #2 해소)
- `OrderForm.tsx`: 지정가 접수(PENDING) 성공 토스트를 기존 체결 토스트와 같은 `<br />` 2줄 패턴으로 변경 — "예약 주문이 접수됐어요." / "지정가에 도달하면 체결돼요."

### 확인했지만 이번엔 손 안 댄 것 (다음 Task로 이월)
- 지정가 주문이 실제로 체결될 때 토스트가 안 옴 — `PENDING` 응답 시 `pendingOrderId`를 세팅하지 않아 이후 체결 이벤트를 구독하지 않는 의도된 설계. `#330`(미체결 예약 목록)에서 목록 UX와 함께 처리하기로 사용자와 결정(2026-09-22)

### 범위 밖 스타일 변경 (같은 세션에 요청받아 함께 처리, `#327` 자체와는 무관)
- `MarketOpenAlert.css`: 시장 브리핑 모달 전체 축소, 이슈 카드 텍스트 축소 후 제목 28px/요약 20px로 재조정
- `AssetsDetailPanel.css`: 거래내역 구분 필터 `is-active` 배경/텍스트를 `var(--color-green)`/`white`로 분리(기존엔 hover와 같은 sky 톤 공유)
- `RankingTable.css`: `.ranking-table__my-rank` 배경 `var(--color-sky-light)` → `var(--color-green-light)`

### 테스트 결과
- `pnpm typecheck`, `pnpm build-nolog` 통과. `pnpm lint`는 이 세션에서 건드리지 않은 파일(`AssetsSummaryCard.tsx`, `NewsPage.tsx`, `MarketOpenAlert.tsx`)의 기존 baseline 에러 6건만 있고 신규 에러 없음
- **브라우저 수동 확인은 못 함** — 이 세션에 브라우저 자동화 도구 없음

### 남은 작업 / 다음 Task
- next_task: `S15P21A401-330`(미체결 예약 목록) → `S15P21A401-329`(예약 취소)
- 브라우저에서 직접 확인 필요: 지정가 콤마 입력/파싱, 종목 전환 시 폼 리셋, 예약 접수 2줄 토스트, 시장가 매수/매도 기존 플로우 회귀, 자산/랭킹 배경색 변경, 모달 축소 레이아웃(모바일 포함)

---

## 랭킹 위젯 실시간 기준 반영 및 정렬 수정 (S15P21A401-300)
- 상태: `implementation: complete / verification: eslint+tsc+build-nolog passed, 이 세션엔 브라우저 도구가 없어 수동 확인 못 함 / commit: pending`
- 브랜치: `feature/front/S15P21A401-300-ranking-realtime`
- Plan: `docs/plans/ranking-realtime-300.md`

### 구현 내용
- `ranking/api/investmentRanking.ts`: 백엔드에 이미 있던 실시간 랭킹 WS 채널(`/topic/rankings/return-rate`, 장중 1분 주기, 손익·수익률 순위를 한 아이템에 동시 포함)을 구독하는 `subscribeRealtimeRanking()` + 로컬 재정렬용 `sortBoard()` 신규. `fetchRankings()` 공용 매핑 지점에 `profit !== 0` 필터를 걸어 `getInvestmentRanking`/`getAllInvestmentRankings`/`searchRanking` 전부에 자동 반영(손익 0원=미거래 추정 유저를 랭킹/내 순위에서 숨김)
- `ranking/components/RankingTable.tsx`, `stock/components/InvestmentRankingPreview.tsx`: 마운트 시 실시간 보드를 1회 구독(탭과 무관, 손익/수익률 순위를 동시에 갖고 있어 탭 전환 시 재구독·재조회 없이 로컬 재정렬만 함). 기존 REST 폴링(`scheduleHourlyRefresh`)은 오프장/WS 미수신 시 fallback + 최초 "내 닉네임" 확보용으로 유지
- `InvestmentRankingPreview.tsx`: REST 요청 크기를 5→20으로 늘려서, 0원 필터링 후에도 상위 5명이 안정적으로 채워지도록 함(클라이언트에서 5개로 슬라이스)
- `InvestmentRankingPreview.css`/`.tsx`: "수익률" 탭일 때만 `table-layout:fixed` 클래스가 빠져서 탭 전환마다 컬럼 폭이 흔들리던 버그 수정 — `RankingTable.css`와 동일하게 `<colgroup>`으로 순위/닉네임/지표 12%/52%/36% 비율을 탭과 무관하게 항상 고정
- 원래 있던 `react-hooks/refs` lint 규칙(렌더 중 ref 접근 금지)에 걸려서, "내 닉네임"을 `useRef` 대신 `useState`로 관리하도록 조정(도출값이 JSX에 쓰이는 렌더 값이라 ref보다는 state가 맞는 선택이기도 함)

### 발견했지만 이번엔 손 안 댄 것
- `scheduleHourlyRefresh.ts` 주석("백엔드가 정시에만 갱신")이 부정확함 — 실제 백엔드 DB 스냅샷 cron은 15분 주기(`0 0/15 * * * *`). 이번 실시간 WS 연동으로 사실상 영향은 없어져서 이름/주석 정정은 범위 밖으로 미룸
- `RankingSearch.tsx`는 실시간 WS 연동 안 함(그때그때 REST 검색으로 충분) — 다만 공용 `fetchRankings()`를 거치므로 0원 필터는 자동 적용됨
- `profile/pages/ProfilePage.tsx:100`(다른 팀원 파일)이 `getInvestmentRanking("amount", 0, 1)`로 내 순위를 조회하는데, 이번 0원 필터 때문에 손익 0원 유저는 마이페이지 랭킹 표시도 `null`이 됨 — 코드 수정은 안 했지만 동작이 바뀌는 부수효과라 기록

### 테스트 결과
- ESLint, `tsc --noEmit`, `pnpm build-nolog` 통과 (`pnpm dev-nolog`로 기동까지 확인, HMR 에러 없음)
- **브라우저 수동 확인은 못 함** — 이 세션에 브라우저 자동화 도구가 없음. 아래 "남은 작업" 항목을 실제 화면에서 직접 확인 필요

### 남은 작업 / 다음 Task
- 장중(백엔드 `game.engine.enabled=true`)에 `/stock`, `/ranking`에서 1분 내 랭킹이 실제로 갱신되는지(네트워크 탭에서 `/topic/rankings/return-rate` STOMP 프레임 수신) 확인
- 장 마감 상태에서 REST fallback으로 정상 표시되는지 확인
- `/stock` 위젯에서 "수익 금액"/"수익률" 탭 전환 시 컬럼 폭이 안 흔들리는지 확인
- 손익 0원 테스트 계정으로 목록/내 순위 카드 어디에도 안 뜨는지 확인
- 확인 후 `/commit`, `/mr`로 마무리

---

## 주식 도메인 다크 모드 (S15P21A401-262)
- 상태: `implementation: complete / verification: eslint+tsc+build-nolog passed, 브라우저 수동 확인 필요 / commit: pending`
- 브랜치: `feature/front/S15P21A401-262-darkmode`
- Plan: `docs/plans/stock-dark-mode-262.md`

### 구현 내용
- 토글 버튼은 신설하지 않음 — 홈 화면의 기존 `localStorage["homeTheme"]`을 그대로 읽어서 반영(사용자 결정)
- `app/styles.css`(공용): `--color-surface` 토큰 신설 + `:root[data-theme="dark"]` 오버라이드 블록 추가
- `app/App.tsx`(공용): `ThemeSync`(신규, `shared/lib/ThemeSync.tsx`) 마운트 — 라우트 전환마다 `localStorage["homeTheme"]`를 다시 읽어 `<html data-theme>`에 반영(`storage` 이벤트가 같은 탭에서 안 울리는 것 우회)
- 담당 화면 CSS 23개 파일의 `background: white`/`#fff` 하드코딩을 `var(--color-surface)`로 일괄 교체
- `StockDetailPanel.tsx`/`RankingTrendChart.tsx`: `lightweight-charts`는 색상을 JS 옵션으로 받아 CSS 변수를 자동으로 못 따라가서, `shared/lib/theme.ts`(신규)의 `readThemeColor()`로 실제 적용된 CSS 변수값을 차트 생성 시점에 한 번 읽어 반영(하드코딩 hex가 기존 토큰과 대부분 정확히 일치함을 확인하고 그대로 매핑, 다크값 별도 보유 안 함)
- (범위 추가, 사용자 요청) `StockBanner.tsx`의 "임시 삭제"였던 배너 이미지를 복구하면서 라이트/다크(`stock_banner_light.png`/`stock_banner_dark.png`) 분기 추가. `MarketStatusBar.css`도 같은 배너를 배경으로 써서 그 줄만 다크 대응(나머지 하드코딩 스타일은 범위 밖)

### 테스트 결과
- ESLint, `tsc --noEmit`, `pnpm build-nolog` 통과

### 남은 작업 / 다음 Task
홈에서 다크 토글 켜고 `/stock`,`/stock/list`,`/assets`,`/ranking`,`/news` 이동하며 배경/텍스트/카드/차트/배너가 다크로 바뀌는지, 라이트 복귀 시 원복되는지 직접 확인 필요. 헤더/nav는 의도적으로 라이트로 남음(공용 파일, 범위 밖). 확인 후 `/commit`, `/mr`로 마무리.

---

## 종목 상세 차트 실시간 시세 틱 반영 (S15P21A401-297)
- 상태: `implementation: complete / verification: eslint+tsc+build-nolog passed, 장 운영시간 수동 확인 필요 / commit: pending`
- 브랜치: `feature/front/S15P21A401-297-chart-tick-graph`
- Plan: `docs/plans/chart-live-tick-297.md`

### 구현 내용
- `StockDetailPanel.tsx`: 캔들 차트가 15초 폴링(`setData()` 전체 재설정)으로만 갱신되던 걸, 이미 1초마다 오던 WS 시세 틱(`/topic/stocks/{stockId}/price`)으로 마지막 봉을 매초 `series.update()`로 증분 갱신하도록 변경
- `liveBarRef`(실시간 추정 중인 마지막 봉)를 신설 — 틱마다 같은 봉 구간이면 고가/저가/종가만 갱신, 봉 경계를 넘으면 새 봉 생성. 15초 폴링(`setData`)이 올 때마다 `liveBarRef`를 서버 값으로 리셋해 드리프트 방지
- `intervalRef`로 최신 interval을 stale closure 없이 읽음(WS 구독 effect는 `stockId`에만 의존, 재구독 방지)
- 일봉(`interval=0`)은 날짜 경계 계산 복잡도 대비 체감 효과가 낮아 범위에서 제외(15초 폴링만 적용, 기존과 동일)
- 백엔드 변경 없음 — 이미 1초 주기로 오던 `currentPrice`만 사용
- (사용자 요청으로 범위 확장, 2026-09-17) **캔들/영역 차트 타입 토글** 추가 — 처음엔 `LineSeries`로 구현했다가 사용자 요청으로 `AreaSeries`(그라데이션 채움)로 교체. 캔들스틱과 나란히 항상 생성해두고 `visible` 옵션으로만 토글(차트 재생성 없음), 실시간 틱 갱신 로직도 영역 시리즈에 그대로 재사용. 선 색상은 브랜드 프라이머리(`#2B8CFE`), 채움은 위쪽 `rgba(43,140,254,0.28)`→아래쪽 `rgba(43,140,254,0.02)` 그라데이션
- (사용자 요청으로 범위 확장, 2026-09-17) **캔들 호버 툴팁** 추가 — `chart.subscribeCrosshairMove()`로 호버 중인 봉의 날짜(요일 포함)/시작/마지막/최고/최저/거래량/등락률을 커스텀 카드로 표시. 진행 중인 실시간 봉(`liveBarRef`)도 조회 대상에 포함. 화면 오른쪽 절반에서는 툴팁이 왼쪽으로 뒤집혀 잘리지 않게 처리. 구현 중 "렌더링 중 ref 접근" lint 에러가 나서, `containerRef.current?.clientWidth`를 렌더가 아니라 크로스헤어 이벤트 핸들러 안에서 미리 읽어 tooltip state에 같이 저장하는 방식으로 수정

### 테스트 결과
- ESLint, `tsc --noEmit`, `pnpm build-nolog` 통과

### 남은 작업 / 다음 Task
장 운영시간(09:00~18:00 KST)에 1/3/15/60분 각 interval에서 매초 실시간 갱신, 봉 경계 전환, interval/종목 전환 시 정상 리셋, 캔들↔영역 토글, 호버 툴팁(진행 중인 봉 포함, 화면 오른쪽에서 뒤집힘) 정상 동작을 직접 확인 필요. 확인 후 `/commit`, `/mr`로 마무리. 다음은 주식 도메인 다크모드.

---

## 매도 시 평단가·실현손익 안내 (S15P21A401-293)
- 상태: `implementation: complete / verification: eslint+tsc+build-nolog passed, 수동 확인 필요 / commit: pending`
- 브랜치: `feature/front/S15P21A401-293-sell-realized-pnl`
- Plan: `docs/plans/sell-realized-pnl-293.md`

### 구현 내용
- `StockListTable.tsx`: "보유 종목" 탭 컬럼을 "전체 종목"과 분리 — 거래량 대신 평단가/평가손익/평가금액/수익률 표시. `holdingStockIds`+`holdingQuantities` 두 state를 `holdingsById: Map<number, Holding>` 하나로 통합. 평가손익/평가금액/수익률은 서버 스냅샷이 아니라 실시간 `item.price`(`/topic/stocks/prices`)와 `averagePrice`/`quantity`를 조합해 매 렌더마다 계산(현재가는 실시간인데 손익만 멈춰있는 불일치 방지)
- (2026-09-17 사용자 지시로 추가 조정) 컬럼을 5개로 재구성: 종목명/보유수량/평단가/(평가손익·수익률 두 줄)/(평가금액·현재가 두 줄). `.stock-list-table__stack-line`(+`--secondary`)으로 한 셀 안에 두 줄 표시, 두 줄 사이 구분선(`--color-divider`) 추가. 이후 요청으로 두 줄 크기를 동일하게 통일하고(현재가도 평가금액과 같은 크기·검은색으로), "보유 종목" 탭에서는 정렬 필터(select/커스텀 드롭다운)를 숨김("전체 종목" 탭에만 노출)
- `OrderForm.tsx` 체결 토스트의 색상 구분 스타일링(기업명/금액/매수매도 진하게, 나머지 연하게)은 사용자가 "이상하다"고 판단해 원복(2026-09-17) — 평범한 텍스트로 복귀
- 매도 체결 토스트의 실현손익 줄(`실현손익 +/-N원 (+/-N%)`) 자체도 사용자 지시로 완전히 제거(2026-09-17) — `pendingOrderRef`의 `averagePrice` 스냅샷, 계산 로직, `.order-form__toast-pnl` CSS까지 함께 정리. "보유 종목" 탭에 이미 평가손익/수익률(미실현) 컬럼이 있어 중복으로 판단한 것으로 보임 — 이 Task(#293)의 최종 결과물은 "보유 종목" 탭 컬럼 개편만 남음
- `OrderForm.tsx`: `pendingOrderRef`에 `averagePrice`를 스냅샷해서, 매도 체결 시 실현손익(`(executedPrice - averagePrice) * quantity`)을 계산해 성공 토스트 세 번째 줄로 표시(부호·색상 포함). 폼 안의 "평단가" 필드는 사용자 지시로 추가했다가 제거(2026-09-17) — "보유 종목" 탭에 이미 평단가 컬럼이 있어서 중복으로 판단, 결과 토스트의 실현손익만 남김
- 색상은 기존 `is-up`/`is-down` + `--color-up`/`--color-down` 컨벤션 재사용(새 색상 값 없음)
- 백엔드 API/DTO 변경 없음 — 전부 이미 있는 필드 조합

### 테스트 결과
- ESLint, `tsc --noEmit`, `pnpm build-nolog` 통과

### 남은 작업 / 다음 Task
브라우저에서 "보유 종목" 탭 실시간 갱신, 매도 폼 평단가 노출, 매도 체결 후 토스트 실현손익 표시를 직접 확인 필요. 확인 후 `/commit`, `/mr`로 마무리.

---

## WebSocket 재연결 churn 수정 (S15P21A401-292)
- 상태: `implementation: complete / verification: eslint+tsc+build-nolog passed, 수동 시나리오 검증 필요 / commit: done (dev에 머지됨)`
- 브랜치: `fix/front/S15P21A401-292-ws-reconnect-churn`
- Plan: `docs/plans/ws-reconnect-churn-292.md`, 원인 분석: `docs/TROUBLESHOOTING.md`

### 구현 내용
- `socketClient.ts` 전면 수정: (A) `isSessionUsable()` false면 연결 시도 자체 안 함, (B) `beforeConnect`에서 만료 시 `refreshAccessToken()` 선갱신 — 실패하면 `clearAuthSession()`+"세션이 만료되어 로그아웃되었습니다" 토스트, (C) `"auth-session-change"`로 로그인/로그아웃 반응, (D) `reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL`+`maxReconnectDelay`로 지수 백오프(라이브러리 내장), (E) `onStompError` 연속 5회 시 회로차단 + "실시간 연결이 끊겼어요" 토스트(순수 네트워크 끊김과 분리해서 이것만 포기 대상으로 취급), (F) 화면 전환만으로 연결을 안 끊고 로그인 세션 동안 유지
- 부수 버그 수정: 연결이 끊겨도 `brokerSubscriptions` 맵이 안 지워져서 재연결 후 실제 재구독이 안 되던 문제 — `onWebSocketClose`에서 초기화
- 구현 중 발견한 경쟁 상태 방지: `stopClient()` 직후 곧바로 재연결되는 경우(로그아웃→로그인 등) 이전 client 인스턴스의 지연된 이벤트가 새 인스턴스 상태를 잘못 건드리지 않도록 `client === newClient` 가드 추가
- 회복 트리거: `"auth-session-change"`, 탭 `visibilitychange`(방치 후 복귀) 둘 다에서 대기 중인 구독자가 있으면 재연결 시도 + 회로차단기 카운터 리셋

### 테스트 결과
- ESLint, `tsc --noEmit`, `pnpm build-nolog` 통과
- 수동 확인(Network 탭, WS 필터): 로그인 상태로 새로고침 시 `/ws` `101 Switching Protocols` 정상 연결 / 화면 전환(`/stock`↔`/assets` 등) 중엔 새 `/ws`가 안 뜨고(F 의도대로 연결 유지) 실시간 시세는 계속 수신됨 / 로그아웃 시 그 연결이 실제로 끊김(C) / 재로그인 시 새 `/ws` `101`로 재연결(C)

### 남은 작업 / 다음 Task
재현이 까다로운 시나리오(만료 토큰 재연결 시 B 갱신 경로, 서버 재기동 후 자동 복구, `onStompError` 5회 회로차단+토스트, 탭 `visibilitychange` 복귀 재시도)는 수동 검증 보류 — 로직은 `@stomp/stompjs` 소스 확인 기반으로 구현됨. 확인 후 `/commit`, `/mr`로 마무리.

---

## 장 오픈 시 실시간 시장 브리핑 알림 (S15P21A401-289)
- 상태: `implementation: complete / verification: target lint + typecheck + build passed / commit: pending`
- 브랜치: `feature/front/S15P21A401-289-briefing-open-modal`
- Plan: `docs/plans/market-open-briefing-alert.md`

### 구현 내용
- `MarketOpenAlert.tsx`(+`.css`) 신규 — 현재 장 스냅샷과 브로드캐스트를 구독해 읽지 않은 최신 세션만 모달로 표시하고, 배경·ESC·X 닫기를 제공하지 않는 읽음 강제 UX 구현
- 모달은 Pretendard를 사용하며, 리플레이 데이터의 과거 `gameDate` 대신 `Asia/Seoul` 기준 현실 날짜를 표시
- 이슈 최대 3개의 제목·키워드를 표시하고, 클릭 시에만 `getSessionBriefing(sessionNo)`로 `issueId`를 찾아 기존 `NewsIssueDetailModal`을 중첩 표시
- `localBriefingRead.ts` 신규 — 마지막 읽음 세션 키(`gameDayNo:sessionNo`)를 `localStorage`에 저장. "읽었어요"와 "뉴스 전체 보기"에서 읽음 처리
- `App.tsx`의 비-풀스크린 서비스 레이아웃에 전역 마운트하여 `/game`, `/main`, `/mypage`에서는 노출하지 않음

### 테스트 결과
- 신규/수정 파일 ESLint 통과
- 전체 `pnpm typecheck` 통과
- `pnpm build-nolog` 통과
- 전체 `pnpm check`는 기존 `ChatbotButton.tsx`, `NewsPage.tsx` lint 오류로 중단(이번 변경 파일 오류 없음)

### 남은 작업 / 다음 Task
15분 장 경계와 실제 백엔드 연결 환경에서 모달 노출·읽음 유지·중첩 상세 동작을 수동 확인해야 함.

### 트리거 조건 재정의 (2026-09-17, 사용자 확인 후 수정)
"이미 읽었는지"만 보고 열던 걸 "실시간으로 새 장이 열리는 순간만" 열도록 변경. 진행 중인 장에 화면에 막 들어온 경우(예: 4번째 장 도중 메인→주식 이동)는 모달이 안 뜨고, 그다음 장(5번째)이 실제로 열릴 때부터 뜸. `localBriefingRead.ts`를 `getLastReadSessionKey/markSessionRead`(읽음 여부 저장) → `getPendingSessionKey/markSessionPending/clearPendingSession`(실시간 전환 감지 시에만 세팅, 읽으면 삭제)로 교체. `MarketOpenAlert.tsx`는 마운트 후 첫 이벤트(진행 중인 장 스냅샷)는 기준점만 세팅하고, 그 이후 세션이 바뀌는 이벤트를 받아야만 pending을 세팅. ESLint/`tsc --noEmit` 통과.

### 배포 전 발견한 회귀 버그 (2026-09-17, 수동 확인 중 발견)
`MarketOpenAlert`가 `/stock` 화면 밖에서도 계속 `/topic/news/market-briefing`·`/app/topic/news/market-briefing`을 구독 상태로 유지하면서, 종목 상세 → 메인(`/stock`)으로 돌아올 때 `MarketBriefingCard`가 새로 마운트돼도 같은 destination이 이미 구독 중이라 브로커에 새 요청이 안 감(`socketClient.ts`의 `subscribeOnBroker`가 `brokerSubscriptions.has(destination)`이면 그냥 반환) → `/app/topic/...`의 "구독 시점 스냅샷 1회"를 못 받고 다음 15분 경계까지 로딩 상태로 멈춤(새로고침하면 구독 상태가 초기화돼서 정상으로 보임). `socketClient.ts`에 destination별 마지막 수신 값 캐시(`lastMessageByDestination`)를 추가해, 뒤늦게 합류하는 리스너에게 캐시된 값을 즉시 재생하도록 수정(같은 destination을 시차 두고 여러 컴포넌트가 구독하는 모든 경우에 재사용되는 일반적인 수정). ESLint/`tsc --noEmit` 통과 확인.

---

## 챗봇 질의응답 UI + 답변 근거 표시 (S15P21A401-219)
- 상태: `implementation: complete / verification: pnpm check(lint+build) passed(챗봇 파일 기준) / commit: pending`
- 브랜치: `feature/front/S15P21A401-219-chatbot-ui`
- Plan: `docs/plans/chatbot-qna-219.md`

### 구현 내용
- `chatbot/` 독립 폴더 신설: mock Q&A 엔진(`api/chatbot.ts`, 키워드 매칭 7개 템플릿 + 미래시점 질문 거절 + 매칭 실패 응답), 우하단 플로팅 버튼(`ChatbotButton.tsx`)이 `open-chatbot` 커스텀 이벤트를 구독해 프리필과 함께 패널을 열도록 구현
- `ChatbotPanel.tsx`: 레퍼런스 이미지(`챗봇.png`)의 채팅기록/도움말/공통 레이아웃만 반영한 2단 오버레이 패널(왼쪽 대화기록·도움말, 오른쪽 메시지·입력창). 상단 카테고리 탭·풀페이지 라우트·후속질문 칩은 의도적으로 제외(후속질문 칩은 처음엔 구현했으나 2026-09-14 사용자 지시로 제거, PHASE.md 방침 유지)
- 기존 `stock/components/ChatbotButton.tsx`(StockPage 전용) 삭제 → `App.tsx`의 `ServiceLayout`에 전역 마운트로 전환(비-풀스크린 라우트 전체 노출), `StockPage.tsx`의 개별 렌더 제거
- `news/NewsDetailPage.tsx`의 "챗봇에 물어보러 가기" 버튼을 `open-chatbot` 이벤트 dispatch로 실제 연결(이슈 제목 기반 프리필)

### 남은 작업 / 다음 Task
브라우저 육안 확인(우하단 버튼 노출, 질문/답변/후속질문 흐름, 뉴스 상세→챗봇 프리필 연동, `/stock` 중복 렌더 회귀 여부)은 사용자가 직접 확인 필요. 확인 후 `/commit`, `/mr`로 마무리. 1차 배포 스코프 내 담당 화면(주식/자산/랭킹/뉴스/챗봇) 전부 구현 완료.

---

## 뉴스 이슈 목록/검색/카테고리/N번째 장 브리핑/상세 (S15P21A401-217)
- 상태: `implementation: complete / verification: passed(육안 확인) / commit: done`
- 브랜치: `feature/front/S15P21A401-217-news-briefing`
- Plan: `docs/plans/news-briefing-217.md` (초기 설계안은 `plans/news-list-detail-119.md` 참고 — 레퍼런스 이미지 확인 후 이슈 브리핑 구조로 전면 재설계)

### 구현 내용
- 게임 하루(09:00~18:00, 9시간)를 36개 "장"(15분 단위)으로 나눠 원하는 장의 AI 이슈 브리핑 조회, 카테고리(시장/산업/기업) 필터 + 검색, 이슈 상세(요약/섹션/키워드/출처기사)
- 이슈 상세 하단에 "챗봇에 물어보러 가기"(UI만)·"주식하러 가기"(`/stock/list` 이동) 버튼 추가
- 백엔드 뉴스/AI 도메인 없어 전부 mock

### 남은 작업 / 다음 Task
북마크 기능은 **1차 배포 범위에서 제외**(사용자 결정, 2026-09-14) — 별도 후속 Task로 미룸. 다음은 챗봇(Phase 6) 진행.

---

## 랭킹 목록/내 순위/유저 검색/변동그래프 실 API 연동 (S15P21A401-216)
- 상태: `implementation: complete / verification: passed(로컬 백엔드 기준) / commit: done`
- 브랜치: `feature/front/S15P21A401-216-ranking-api`
- Plan: `docs/plans/ranking-api-integration-216.md`

### 구현 내용
- `ranking/` mock을 `GET /api/v1/rankings`, `/rankings/me/history` 실 API로 교체. 서버 페이지네이션 전환, 서버가 내려주는 `myRanking`으로 "내 순위" 판정(기존 `localStorage` 닉네임 비교 로직 삭제), 백엔드에 없는 `totalAsset` 필드 제거
- `RankingTrendChart` UX 폴리싱: TradingView 로고 숨김(`StockDetailPanel` 차트도 동일), y축을 전체 참가자 기준(1위~전체 인원)으로 고정, x축 `MM/DD` 포맷, `!` 아이콘 hover 툴팁, 축 색상 강조
- `stock/components/InvestmentRankingPreview.tsx`도 반영 + Top5 버그 수정

### 남은 작업 / 다음 Task
없음(완료). 다음은 뉴스(#217) 진행함.

---

## 종목/차트/매수매도/보유자산 실 API 연동 (S15P21A401-215)
- 상태: `implementation: complete / verification: partial(장 운영시간 제약) / commit: done`
- 브랜치: `feature/front/S15P21A401-215-stock-api-integration`
- Plan: `docs/plans/stock-api-integration-215.md`

### 구현 내용
- `stock`/`assets` 도메인 mock 전체를 백엔드 실 API + WebSocket(STOMP)으로 교체. 종목 목록/상세/차트, 실시간 시세, 매수/매도 주문, 보유자산/거래내역/손익캘린더
- 종목 식별자를 `code`(문자열) → `stockId`(숫자)로 전면 전환, `@tanstack/react-query`·`@stomp/stompjs` 최초 도입
- 현금 잔액 API가 없어 "총자산"은 보유종목 평가금액 기준으로만 표시, 주문은 시장가만 지원(지정가 UI 제거)

### 확인된 별도 버그(백엔드팀 공유 필요, 프론트 원인 아님)
- 프로덕션 CORS에 배포 도메인 자체가 허용 목록에서 빠짐
- `GET /api/v1/portfolio/transactions`가 Postgres 파라미터 타입 추론 오류로 500

### 남은 작업 / 다음 Task
종목 상세/차트/실시간시세/매수매도는 게임 장 운영시간(09:00~18:00 KST) 제약으로 이번 세션(새벽)엔 로컬 백엔드로도 미확인 — 장 시간에 재확인 필요.

---

## 일별 손익 캘린더 (S15P21A401-165)
- 상태: `implementation: complete / verification: pnpm check passed, 육안 확인 진행 중 / commit: pending`
- 브랜치: `feature/front/S15P21A401-165-daily-pnl-calendar`
- Plan: `docs/plans/daily-pnl-calendar-165.md`

### 구현 내용
- `assets/api/dailyPnl.ts` 신규 — 날짜 시드 기반 mock 일별 손익(`stockDetail.ts` 시드 패턴 재사용), 오늘 이후 날짜는 데이터 생성 안 함
- `assets/components/PnlCalendar.tsx`(+`.css`) 신규 — 월 그리드 캘린더(라이브러리 없이 CSS grid, CLAUDE.md 확정 스택), 이전/다음달+오늘 네비게이션, 손익 구간별 색상(만원 단위 축약 표시), 거래내역 있는 날짜 dot 표시, 미래 날짜 비활성화, 범례
- `assets/components/DailyRecordPanel.tsx`(+`.css`) 신규 — 선택 날짜의 일손익/일수익률 + 그날 매수매도 종목 미니 테이블
- `assets/AssetsPage.tsx`/`.css` — 2열 그리드로 재구성(좌: 자산현황+보유자산상세, 우: 캘린더+투자기록)
- `assets/components/AssetsSummaryCard.tsx` — 전일 대비 줄에 "전일 대비" 라벨 텍스트 추가

### UI 폴리싱 (사용자 피드백 여러 차례 반영)
오늘 날짜 별도 표시 제거(선택한 날짜만 테두리로 구분) → 선택 스타일도 채워진 원+배경틴트에서 심플한 셀 테두리만으로 재조정, 셀 너비 균일화 후 금액 잘림 문제를 만원 단위 축약으로 해결, 범례 세로 2줄→가로 한 줄(간격 16px, "이상"/"이하" 텍스트 유지)로 재조정.

### 발견 및 수정한 버그 (범위 밖이지만 치명적이라 같이 처리)
`StockDetailPanel.tsx` 캔들스틱 차트 미표시 버그. 원인: 차트 생성 effect가 `[]` 의존성이라 `detail===null`인 첫 렌더(차트 컨테이너 미존재) 때만 실행 → 데이터 로드 후 컨테이너가 생겨도 재실행 안 됨. `[detail !== null]`로 의존성 변경해서 해결(종목 전환 시 차트 재생성은 안 일어나게 boolean으로 처리). 코드리뷰로 함께 발견된 나머지 5개 이슈(OrderForm 상태 미초기화/검증 부족, StockRankingPreview Top5 미적용, 에러 처리 부재, stock↔assets 양방향 의존)는 `PHASE.md` "확인 필요"에 기록, 범위가 커서 이번엔 안 고치고 별도 `fix` 브랜치에서 처리 예정.

### 테스트 결과
- `pnpm check` 통과
- 사용자 육안 확인 진행 중 (여러 UI 피드백 반영하며 재확인 중)

### 남은 작업 / 다음 Task
Phase5(랭킹) 작업 먼저 진행 후, `fix` 브랜치로 돌아와 `PHASE.md` "확인 필요"의 버그 2~6번 처리.

---

## 자산 페이지 레이아웃 + 보유종목 + 거래내역 (S15P21A401-164)
- 상태: `implementation: complete / verification: passed / commit: pending`
- 브랜치: `feature/front/S15P21A401-164-assets-layout`
- Plan: `docs/plans/assets-layout-164.md`

### 구현 내용
- `assets/api/portfolio.ts`, `assets/api/holdings.ts` 신규 — 각각 `stock/api/portfolio.ts`, `stock/api/holdings.ts`에서 이동 (Portfolio 도메인은 STRUCTURE.md 소유권 기준 `assets/` 소관인데 `stock/`에 잘못 위치해 있던 걸 바로잡음). `stock/components/AssetSummaryCard.tsx`/`StockDetailPanel.tsx`/`StockListTable.tsx`/`HoldingSummaryCard.tsx`/`OrderForm.tsx`는 import 경로만 수정, 동작 동일
- `portfolio.ts`에 `dayChange`/`dayChangeRate` 필드 추가 (전일 대비 표시용)
- `holdings.ts` mock을 4종목(AT/CM/BT/EN)으로 확장
- `assets/api/transactions.ts` 신규 — 거래내역 mock 12건
- `assets/components/AssetsSummaryCard.tsx`(+`.css`) 신규 — 총자산/총손익/총수익률 3열 + 전일 대비
- `assets/components/HoldingsTable.tsx` 신규 — 보유종목별 종목명/보유수량/평가손익/평가금액/현재가/수익률/매입금액/평균단가 (현재가는 `stock/api/stockRanking.ts` 재사용)
- `assets/components/TransactionsTable.tsx` 신규 — 거래내역 리스트, 종목명 검색 + 구분(전체/매수/매도) 필터 + 페이지네이션(10개씩, `StockListTable`과 동일 패턴)
- `assets/components/AssetsDetailPanel.tsx`(+`.css`) 신규 — "보유 종목 (N)"/"전체 거래내역" 탭 스위처, 두 테이블 공용 스타일(`.assets-table`) 보유
- `assets/AssetsPage.tsx` 교체 — `StockBanner`+`MarketStatusMini` → `AssetsSummaryCard` → `AssetsDetailPanel`

### 스코프 관련 메모
- 처음엔 "레이아웃 + 자산현황 카드"만 하기로 좁혔다가, 사용자가 작업 중 Jira `#164` 제목을 "자산 페이지 레이아웃 및 보유종목, 거래내역 구현"으로 갱신하며 보유종목/거래내역까지 스코프 확장
- 거래내역 필터/페이지네이션은 원래 Phase3 T3(캘린더) 연동 때 같이 하자고 제안했으나, 사용자가 지금 바로 하기로 결정
- 일별 손익 캘린더 + 날짜별 투자 기록 패널(레퍼런스 이미지 우측 블록)은 이번 스코프 아님 — Phase3 T3

### 발견한 이슈 (PHASE.md "확인 필요"에 기록)
종목 식별자 불일치: FE mock(이 도메인 전체)은 `code`(string)로 종목을 식별하는데, 백엔드 `StockSummaryResponse`는 `stockId`(number)를 씀. 실 API 연동 시 stock 도메인 전체(타입/라우트 파라미터/mock 키)를 `code`→`stockId`로 교체해야 함. `Portfolio`/거래내역은 백엔드에 엔티티/컨트롤러가 아직 없어 비교 대상 없음.

### 테스트 결과
- `pnpm check` 통과
- 사용자가 `/assets` 화면(레이아웃/자산현황/보유종목/거래내역 탭+필터+페이지네이션) 및 회귀 대상(`/stock` 메인, `/stock/list/:code`) 수동 확인 완료

### 남은 작업 / 다음 Task
Phase3 T3(일별 손익 캘린더 + 날짜별 투자 기록). 같은 Jira `#164`를 더 확장할지, 별도 이슈로 뗄지는 다음 착수 시 확인 필요.

---

## 종목 목록 및 차트 (S15P21A401-154)
- 상태: `implementation: complete / verification: passed / commit: pending`
- 브랜치: `feature/front/S15P21A401-154-stock-list-chart`

### 구현 내용
- `api/mockStocks.ts` 신규 — 종목 mock 데이터 단일 소스로 추출, `stockRanking.ts`가 재사용하도록 리팩터 (동작 동일)
- `api/stockDetail.ts` 신규 — `getStockDetail(code)`, `getStockChart(code)`(OHLC 30일치, code 기반 시드로 새로고침해도 값 고정)
- `lightweight-charts` 설치 (v5, `addSeries(CandlestickSeries, ...)` API)
- `components/StockListTable.tsx`(+`.css`) — 종목 전체 목록, 행 클릭 시 `/stock/list/:code`
- `components/StockDetailPanel.tsx`(+`.css`) — 종목 상세 + 캔들스틱 차트 (매수/매도 폼은 이번 스코프 아님)
- `pages/StockListPage.tsx` — 목록(좌) + 상세패널(우, code 있을 때만) 2열 레이아웃

### 테스트 결과
- `pnpm check` 통과 (도중 `eslint-plugin-react-hooks`의 `set-state-in-effect` 신규 룰에 걸려서 이펙트 내 동기 `setState` 한 줄 제거함)
- `/stock` 메인의 "실시간 주목 종목" 미리보기 → 상세 이동 링크도 정상 확인

### 추가 (Figma "주식 목록(전체종목,매수)" 참고 이미지 비교 후, 2026-09-09)
- `api/mockStocks.ts` — 종목 24개로 확장 (기본 5개 + 시드 생성 19개), 페이지네이션 확인용
- `api/holdings.ts` 신규 — 보유 종목 mock (AT, CM 2종목)
- `StockListTable.tsx` — "전체 주식 목록"/"보유 종목" 탭, 검색창(종목명), 정렬 드롭다운(거래량/상승률/하락률), 페이지네이션(10개씩) 추가
- `hooks/useMarketStatus.ts` 신규 — `MarketStatusBar`/`MarketStatusMini`가 공유하는 폴링+보간 로직 추출 (중복 제거)
- `utils/formatTime.ts` 신규 — 시각/카운트다운 포맷 함수 추출
- `components/StockBanner.tsx`(+`.css`) 신규 — `StockPage`/`StockListPage`가 공유하는 배너, children으로 오버레이 내용만 다르게
- `components/MarketStatusMini.tsx`(+`.css`) 신규 — `/stock/list` 배너 위 컴팩트 시장상태 카드 (날짜/뱃지/장마감 카운트다운)
- `api/stockDetail.ts` — `getStockIntradayChart(code, interval)` 추가(9:00~15:30 분봉 mock), `StockChartPoint.time`을 `UTCTimestamp` 숫자로 통일(일봉/분봉 공용)
- `StockDetailPanel.tsx` — 시가/고가/저가/거래량 통계, 차트 기간 탭(1일/1주)+간격 탭(1분/3분/15분) 추가
- `components/HoldingSummaryCard.tsx`(+`.css`) 신규 — 보유수량/평균매수가/평가금액/평가손익/수익률 (미보유 시 안내 문구)
- `components/OrderForm.tsx`(+`.css`) 신규 — 매수/매도 탭, 가격/수량 스테퍼, 빠른수량 버튼, 예상금액, 제출 시 mock 확인 메시지만 표시 (**실제 체결·잔고 반영 없음** — Order API 없음, `#113`/`#114` 사실상 UI 레벨로 충족)

### 남은 작업 / 다음 Task
Figma 레퍼런스 대비 남은 항목은 대부분 반영 완료. 남은 건 실 API 연동(백엔드 준비되면), 매수/매도 제출 시 실제 잔고/보유량 반영(전역 상태 필요)

---

## 주식 메인 UI (S15P21A401-151)
- 상태: `implementation: complete / verification: passed / commit: pending`
- 브랜치: `feature/front/S15P21A401-151-stock-main-layout`

### 구현 내용
- `src/features/stock/api/marketStatus.ts`, `api/portfolio.ts`, `api/stockRanking.ts` 신규 — mock 데이터 (백엔드 API 없음)
- `src/features/stock/components/MarketStatusBar.tsx`(+`.css`) — 날짜/장상태뱃지/진행바(현재시각 말풍선 포함)/HH:MM:SS 카운트다운. 5초마다 `getMarketStatus()` 폴링 + 폴링 사이는 로컬에서 1초씩 보간(서버값 기준 보정, 클라이언트가 독립적으로 시간 계산 안 함)
- `src/features/stock/components/AvailableBalanceCard.tsx`(+`.css`) — 투자 가능 자금 카드
- `src/features/stock/components/StockRankingPreview.tsx`(+`.css`) — 실시간 주목 종목 Top5, 정렬 탭(거래량/상승률/하락률) 클릭 시 클라이언트에서 재정렬, "더보기"는 `/stock/list`로 연결
- `src/features/stock/components/InvestmentRankingPreview.tsx`(+`.css`) — 투자 랭킹 Top5, 수익금액/수익률 탭, "더보기"는 `/ranking`으로 연결. `api/investmentRanking.ts` mock (Ranking API 없음)
- `src/features/stock/components/MarketBriefingCard.tsx`(+`.css`) — 오늘의 시장 브리핑 카드. `api/marketBriefing.ts` mock (뉴스/AI 브리핑 API 없음)
- `src/features/stock/components/AvailableBalanceCard.tsx` → `AssetSummaryCard.tsx`로 확장 — 투자가능금액만 있던 카드에 총자산/평가손익/수익률 추가 (`#116` 상당, Figma "내 자산 현황" 참고). 미니차트는 제외 (라이브러리/작업량 큼, 이후 폴리싱 패스)
- `src/features/stock/components/ChatbotButton.tsx`(+`.css`) — 우하단 플로팅 버튼 UI만 (기능은 Phase6에서). 지금은 `stock/` 안에 두고, Phase6 착수 시 `chatbot/` 폴더로 옮길 것
- `src/features/stock/pages/StockPage.tsx` — 배너 → 시장상태바 → (자산카드 | 종목순위 미리보기) → (투자랭킹 미리보기 | 시장 브리핑) → 챗봇 버튼. 참고 이미지("주식 메인.png") 기준으로 레이아웃 확장 — 원래 다른 Phase 소관으로 미뤄뒀던 위젯들이지만 사용자가 이번 Task에 포함시키기로 함 (미리보기 데이터만, 실 도메인 페이지는 여전히 각자 Phase에서 구현)
- 별도로 `HomePage.tsx`(팀원 merge 충돌로 유실된 테마/스케일 훅 복구), 이미지 경로 수정(`stock_banner.png`, `items/money.png`)도 같이 처리됨

### 테스트 결과
- `pnpm check` 통과

### 남은 작업 / 다음 Task
`PHASE.md` P0 순서 재개: Phase1 T2(종목목록, `/stock/list`) → Phase2 T1 → Phase2 T2 → Phase3 T1

---

## Task 0 — 주식화면 공통 레이아웃 (S15P21A401-150)
- 상태: `implementation: complete / verification: passed / commit: pending / next_task: phase1-t2` (자세한 건 `plans/task-0-common-layout.md` 참고)
- 브랜치: `feature/front/S15P21A401-150-stock-common-layout`

### 구현 내용
- `src/shared/ui/ProfileMenu.tsx` 신규: `HomePage`에 있던 프로필 드롭다운(닉네임/마이페이지/로그아웃, 클릭외부·ESC 닫힘)을 공통 컴포넌트로 추출. `balance` prop으로 잔액 표시 여부 선택 가능
- `src/features/home/HomePage.tsx`: 인라인 드롭다운 로직 제거, `ProfileMenu` 사용으로 교체. `HomePage.css`는 선택자만 `.home-profile .profile-menu__*`로 재타깃 (스타일 값 동일, 시각적 회귀 없음)
- `src/shared/ui/Header.tsx`: nav 3탭(메인/게임/모의투자) → 5탭(**게임/주식/뉴스/자산/랭킹**, "홈" 탭 없음 — 로고가 `/main` 링크)으로 변경, 알림벨 아이콘 + `ProfileMenu`(잔액 표시) 추가. 실제 노출 라우트는 `/stock`,`/stock/list`,`/assets`,`/ranking`,`/news`뿐 (`/main`,`/game`,`/mypage`,`/login`은 영향 없음)
- `src/app/styles.css`: 헤더용 `.header-actions`, `.header-bell`, `.profile-menu*` 스타일 추가
- `src/features/ranking/RankingPage.tsx`, `src/features/news/NewsPage.tsx` 신규: placeholder
- `src/features/stock/pages/StockPage.tsx`(대시보드, `/stock`), `StockListPage.tsx`(신규, 목록+상세+매수매도 통합 1페이지, `/stock/list`+`/stock/list/:code`), `src/features/assets/AssetsPage.tsx`(신규, `/assets`) — 나머지 P0 화면 라우트 스캐폴딩까지 확장
- `src/app/App.tsx`: `/ranking`, `/news`, `/assets`, `/stock/list`, `/stock/list/:code` 라우트 등록
- 폴더 구조를 "화면 하나당 폴더 하나, 평평하게"로 재조정 (`stock/`, `assets/`, `ranking/`, `news/` 형제 폴더), 각 형제 폴더에 `@../stock/CLAUDE.md` import용 CLAUDE.md 추가
- `frontend/CLAUDE.md`(루트) 신규 — 규칙 없는 라우터 전용
- `eslint.config.mjs` 신규, `package.json`에 `typecheck`/`check` 스크립트 추가

### 테스트 결과
- `pnpm check`(lint+typecheck+build): 통과 (2026-09-09 기준)
- 화면 수동 확인: 사용자가 브라우저에서 직접 확인 완료

### 안 한 일 (Plan대로)
- 시장상태바/카운트다운, 잔액 실제 API 연동, Ranking/News/Assets/StockList 페이지 실제 콘텐츠 → 이후 Phase에서 진행

### 남은 작업 / 다음 Task
`PHASE.md`의 "일정 재검토" 기준 P0 순서: **Phase1 T2(종목목록 & 실시간순위, #108·#109)** → Phase2 T1(종목상세) → Phase2 T2(매수/매도) → Phase3 T1(보유자산).
Phase1 T1(시장상태·투자금요약, #107·#112)은 P1로 보류.

---
