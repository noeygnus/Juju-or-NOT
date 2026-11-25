# Plan — WebSocket 재연결 churn 수정 (S15P21A401-292)

브랜치: `fix/front/S15P21A401-292-ws-reconnect-churn`
Jira: `S15P21A401-292` "[FE] WebSocket 재연결 churn 수정 — 미인증 연결 차단·토큰 갱신·백오프"

## 목표
백엔드팀 제보("WebSocket 요청이 너무 많다")에 대응해 `stock/api/socketClient.ts`의 재연결 로직을 고친다. 자세한 원인 분석은 `docs/TROUBLESHOOTING.md`의 "2026-09-17 버그: WebSocket 재연결 churn" 항목 참고 — 핵심은 (1) 화면을 오래 방치해 토큰이 만료된 뒤 연결이 끊기면 만료된 토큰으로 3초마다 영원히 재시도하는 것, (2) 화면 전환만으로도 마지막 구독자가 사라지면 연결 자체를 끊어서 재연결이 반복되는 것 두 가지.

## 배경 조사
- `auth/authStorage.ts`: `isSessionUsable(session)`(로그인+미만료 판별), `saveAuthSession`/`clearAuthSession`이 `"auth-session-change"` 이벤트를 디스패치함(로그인/로그아웃마다)
- `auth/authApi.ts`: `refreshAccessToken()` — 만료 시 재발급, 실패 시 `ApiError` throw. 리프레시 토큰 자체는 httpOnly 쿠키라 JS가 안 가짐(`credentials: "include"`로만 전송)
- `stock/api/httpClient.ts`: REST 401 → `refreshAccessToken()` 1회 재시도 — 이미 있는 패턴, WS도 이 패턴을 그대로 가져다 씀
- `StompAuthChannelInterceptor.java`: CONNECT 프레임만 검증(메시지마다 재검증 안 함), 최근 진단 로깅 추가됨(`reason=MISSING_OR_MALFORMED_HEADER`/`INVALID_OR_EXPIRED_TOKEN`) — 백엔드도 이미 같은 원인을 의심 중
- `@stomp/stompjs@7.3.0` 소스 직접 확인(`node_modules/.pnpm/@stomp+stompjs@7.3.0/.../client.js`): `reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL` + `maxReconnectDelay` 내장 지원, 연결 성공 시 `_nextReconnectDelay`를 `reconnectDelay`로 자동 리셋함 — 수동으로 `reconnectDelay`를 뮤테이션할 필요 없음
- `_connect()`가 `await beforeConnect(this)` 직후 `if (!this.active) return`으로 체크함을 소스로 확인 — `beforeConnect` 안에서 `client.deactivate()`를 호출하면(아직 `_stompHandler` 없는 시점이라 동기적으로 `INACTIVE`가 됨) 그 연결 시도를 깨끗하게 취소할 수 있음(검증됨, 실측 테스트는 아니지만 소스 레벨로 확인)
- `OrderForm.tsx`가 이미 WS 관련 실패를 `toast.error(...)`로 안내하는 선례가 있음(체결 결과 15초 타임아웃) — 새 토스트 문구도 이 컨벤션을 따름
- 기존 `stock/api/socketClient.ts`에 이미 있는 별개 이슈(2026-09-17 확인, 이번 티켓 스코프에 포함): `subscribeOnBroker`가 `brokerSubscriptions.has(destination)`면 그냥 반환하는데, 연결이 끊겨도 이 맵이 안 지워져서 재연결 성공 후 실제로는 재구독이 하나도 안 일어나는 잠재 버그

## 수정 파일
- `stock/api/socketClient.ts` — 아래 6가지 적용

### A. 미인증 연결 차단
`ensureClient()`가 `isSessionUsable(getAuthSession())`이 아니면 `null`을 반환하고 연결 시도 자체를 안 함. `subscribeTopic`은 리스너를 `listenersByDestination`엔 등록해두되(나중에 로그인되면 자동 재개되도록) 실제 연결은 보류.

### B. `beforeConnect`에서 토큰 갱신
- 세션 자체가 없으면(로그아웃) → 연결 중단(`stopClient()`)
- 세션은 있는데 만료됐으면 → `refreshAccessToken()` 시도 → 성공하면 새 헤더로 계속 진행
- **실패하면**(리프레시가 실제로 실패했다는 확실한 증거가 있는 경우) → `stopClient()` + `clearAuthSession()` + `toast.error("세션이 만료되어 로그아웃되었습니다. 다시 로그인해 주세요.")`. E와 다르게 "재로그인 필요"라고 단정해도 되는 근거가 있어서 명확히 안내하고 로컬 세션도 정리함(다음 REST 요청/`ProtectedRoute`가 곧바로 로그아웃 상태로 판정하게)

### C. 로그인/로그아웃 반응
모듈 스코프에서 `window.addEventListener("auth-session-change", ...)`:
- 로그아웃(세션 없음) → `stopClient()`로 완전 정리
- 로그인/갱신됨 & 대기 중인 구독자가 있는데 연결이 없으면 → `ensureClient()` 재시도

### D. 지수 백오프
`reconnectDelay: 3000`, `reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL`, `maxReconnectDelay: 30000`로 교체(라이브러리 내장 기능, 수동 구현 없음).

### E. 회로차단기 (인증 실패 전용)
`onStompError`(서버가 CONNECT를 거부하는 경우 — 이 앱에서는 사실상 인증 실패)가 연속 5회(`MAX_CONSECUTIVE_ERRORS`)면 `stopClient()` + `toast.error("실시간 연결이 끊겼어요. 새로고침 후 다시 시도해 주세요.")` 1회 안내. `onConnect` 시 카운터 리셋.
**순수 네트워크 끊김(`onWebSocketError`/`onWebSocketClose`, STOMP ERROR 프레임이 아닌 경우)은 이 카운터에 안 넣음** — 서버가 살아있는데 인증만 계속 실패하는 상황과, 서버/네트워크 자체가 일시적으로 죽은 상황을 구분: 후자는 D의 백오프로 계속(최대 30초 간격) 재시도하는 게 맞음(사람 개입 없이 자동 복구되어야 하는 케이스). 전자만 "재시도해도 절대 성공 못 하는" 상태라 포기 대상.

### F. 화면 전환만으로 연결을 끊지 않음
`subscribeTopic`의 반환 함수에서 "마지막 구독자가 사라지면 `client.deactivate()`" 로직 제거. 연결은 C(로그아웃)에서만 완전히 끊음 — 로그인 세션 동안은 화면을 오가도 계속 유지.

### (부수 수정) 재연결 시 재구독 안 되는 버그
`onWebSocketClose`(또는 재연결 시도 직전)에서 `brokerSubscriptions.clear()`로 초기화 — `listenersByDestination`(무엇을 구독해야 하는지)은 그대로 두고, "지금 실제로 브로커에 구독돼 있는지" 북마크만 지워서 다음 `onConnect`가 전부 다시 구독하게 만듦.

### 회복 트리거 (E가 멈춘 뒤)
- `"auth-session-change"`(C와 동일 리스너 재사용)
- `document.visibilitychange`로 탭이 다시 보이는 시점 — 방치 후 복귀 시나리오에 자동 대응. 둘 다 `consecutiveErrors`를 리셋하고 대기 중인 구독자가 있으면 `ensureClient()` 재시도

## 이유
- B/E를 분리한 이유: "재로그인이 필요한 상태"와 "서버 장애로 일시적으로 안 되는 상태"는 회복 방법이 다름(전자는 사람이 로그인해야, 후자는 시간이 지나면 저절로) — 하나로 뭉치면 후자에서도 사용자에게 뭘 시켜야 할지 애매해짐
- F(연결 유지)와 부수 버그 수정을 묶은 이유: F를 적용하면 연결이 오래 유지되므로, 지금까지 "화면 전환마다 연결을 새로 만들어서 우연히 안 드러났던" 재구독 버그가 바로 노출됨 — 같이 안 고치면 F 적용 직후 실시간 데이터가 아예 안 오는 회귀가 생김
- 토스트 1회 안내(E)만 넣고 자동 로그아웃/리다이렉트를 안 넣은 이유: 기존 REST 실패 처리 컨벤션과 일관성 유지, 이번 티켓 스코프를 `socketClient.ts` 안으로 한정

## 안 할 일
- 수동 "재연결" 버튼 등 UI 추가 — visibility 기반 자동 재시도로 충분하다고 판단, 요청도 없었음
- 리프레시 실패 시 전역 강제 로그아웃/리다이렉트 — 기존 REST 컨벤션과 다르게 소켓만 더 공격적으로 만들지 않음(필요해지면 별도 티켓)
- 동시 다발 `refreshAccessToken()` 호출 dedupe(`httpClient.ts`에도 이미 있는 기존 패턴, 이번 스코프 아님)
- `MarketOpenAlert`/`MarketBriefingCard`가 쓰는 destination별 마지막 값 캐시(`lastMessageByDestination`) — 별도 브랜치(`feature/front/S15P21A401-289-briefing-open-modal`)에서 이미 처리됨, 병합 시 두 브랜치가 `subscribeTopic` 근처를 같이 건드리므로 충돌 가능성 있음(수동 병합 필요)

## 테스트 방법
- `pnpm check` 통과
- 수동 확인:
  - 로그아웃 상태로 새로고침 → WS 연결 시도 자체가 없는지(Network 탭)
  - 로그인 후 정상 연결 → `/stock`↔`/assets` 등 오가도 연결이 안 끊기는지(Network 탭에서 WS 프레임 하나로 유지)
  - 로그아웃 → 연결이 즉시 끊기는지
  - (재현 어려움, 가능하면) 만료된 토큰으로 재연결 시도 → 갱신 성공 시 정상 복구, 리프레시도 실패 시 조용히 멈추는지
  - 서버 강제 종료 후 재기동 → 백오프 간격으로 재시도하다 자동 복구되는지(회로차단기 안 걸리는지)
  - `onStompError` 5회 이상 강제 발생 → 토스트 뜨고 멈추는지, 이후 탭 전환(visibilitychange)하면 재시도하는지
- 회귀: 실시간 시세(`StockListTable`/`StockDetailPanel`), 주문 결과(`OrderForm`), 시장 브리핑(`MarketBriefingCard`) 정상 수신 확인

## 구현 중 변경된 부분 (Plan 대비)
- `ensureClient()` 내부에서 `client = new Client(...)`를 바로 모듈 변수에 대입하지 않고 `newClient` 지역 변수로 먼저 만든 뒤, `onConnect`/`onStompError`/`onWebSocketClose` 콜백 안에서 `client === newClient`로 "내가 여전히 현재 활성 client인지" 확인하도록 추가. 로그아웃 직후 바로 로그인하는 것처럼 `stopClient()`와 재연결이 빠르게 연달아 일어나면, 이전 인스턴스의 close/error 이벤트가 뒤늦게 도착해 새 인스턴스의 `brokerSubscriptions`를 잘못 지우는 경쟁 상태를 막기 위함(설계 단계에선 미처 못 봤다가 구현 중 발견)

## 상태
```
implementation: complete
verification: eslint/tsc --noEmit/build-nolog 통과, 수동 시나리오 검증 필요
commit: pending
next_task: -
```
