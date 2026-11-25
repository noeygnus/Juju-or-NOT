# 트러블슈팅 / 결정 기록

## 2026-09-17 버그: WebSocket 재연결 churn — 화면 방치 후 만료 토큰으로 무한 재연결 (S15P21A401-292)

### 증상
백엔드팀 제보: "WebSocket 요청이 너무 많다." `StompAuthChannelInterceptor`에 이미 진단용 로깅(`reason=MISSING_OR_MALFORMED_HEADER`/`INVALID_OR_EXPIRED_TOKEN`)이 추가된 상태였음 — 백엔드도 같은 걸 의심하고 있었음.

### 원인 — 로그인부터 재현까지 전체 흐름
1. **로그인**: `exchangeOAuthCode()`가 `accessToken`(+만료시각)을 `localStorage`(`joojooAuth`)에 저장. 리프레시 토큰은 JS가 안 가짐(서버가 httpOnly 쿠키로 보유)
2. **WS 최초 연결**: `socketClient.ts`의 `ensureClient()`가 `localStorage`의 `accessToken`을 읽어 `Authorization: Bearer ...`로 STOMP `CONNECT` 전송 → `StompAuthChannelInterceptor`가 **이 시점에만** 검증
3. **오래 켜둬도 괜찮음**: 연결이 살아있는 동안은 재검증이 없어서, 토큰이 나중에 만료돼도 이미 맺어진 연결 자체는 안 끊김
4. **화면 방치 → 연결이 끊김**: 장시간 미조작으로 화면이 꺼지거나 브라우저가 백그라운드로 밀리면, 노트북/OS 절전, 와이파이 재협상, 또는 백그라운드 탭이라 하트비트가 제때 안 오가는 것 중 하나로 연결이 끊김(토큰과 무관한 순수 물리적 단절)
5. **재연결 시도, 근데 이미 토큰 만료**: `beforeConnect`가 만료 여부 확인 없이 그대로 헤더를 재사용 → 서버가 `INVALID_OR_EXPIRED_TOKEN`으로 거부
6. **무한 반복**: `reconnectDelay: 3000` 고정이라 성공 조건(사람이 돌아와 재로그인)이 생기기 전까지 **3초마다 영원히 거부→재시도**. 이게 백엔드가 본 "사용자 없이 CONNECT 대량 거부"

이와 별개로, `/stock`↔다른 화면(자산/랭킹 등)을 오갈 때마다 `subscribeTopic`의 마지막 구독자가 사라지면 연결 자체를 `deactivate()`해버리는 로직이 있어, 정상적인 화면 전환만으로도 재연결이 반복되는 별도 경로도 확인함.

### 해결 (Plan: `docs/plans/ws-reconnect-churn-292.md`)
`socketClient.ts`에 6가지 적용:
- **A**: `isSessionUsable()` false면 연결 시도 자체를 안 함(미인증 연결 차단)
- **B**: `beforeConnect`에서 토큰 만료 시 `refreshAccessToken()` 먼저 시도. **갱신도 실패하면**(재로그인이 확실히 필요한 증거가 있는 경우) `clearAuthSession()` + "세션이 만료되어 로그아웃되었습니다" 토스트 후 연결 중단
- **C**: `"auth-session-change"` 이벤트로 로그인/로그아웃에 반응(로그인 시 대기 구독 재개, 로그아웃 시 완전 정리)
- **D**: 고정 3초 대신 `@stomp/stompjs@7.3.0` 내장 `reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL` + `maxReconnectDelay: 30000`로 지수 백오프
- **E**: `onStompError`(서버의 CONNECT 거부, 이 앱에선 사실상 인증 실패) 연속 5회 시 재연결 자체를 멈추는 회로차단기 + "실시간 연결이 끊겼어요" 토스트 1회
- **F**: 화면 전환만으로 연결을 끊지 않고, 로그인 세션 동안은 유지(로그아웃 시에만 진짜로 끊음)
- (부수 발견) 재연결 성공 후 `brokerSubscriptions` 맵이 안 지워져서 실제 재구독이 안 되는 잠재 버그도 같이 수정
- (구현 중 발견) `stopClient()` 직후 곧바로 재연결되는 경우(로그아웃→로그인 등) 이전 client 인스턴스의 지연된 이벤트가 새 인스턴스 상태를 잘못 건드리지 않도록 `client === newClient` 가드 추가

### 재연결 간격이 정확히 어떻게 동작하는가 (D·E 관계 정리)
"3초마다 재연결"이 첫 시도에만 해당되는 값이라 헷갈리기 쉬워서 명확히 기록:
- **첫 시도는 3초 뒤**, 이후 실패할 때마다 **지수적으로 늘어남**: 3초 → 6초 → 12초 → 24초 → **30초에서 상한**(`maxReconnectDelay`). 연결에 성공하면 다음 실패 시 다시 3초부터 시작(라이브러리가 자동 리셋)
- **인증 거부(`onStompError`)가 연속 5회면 완전히 멈춤**(E) — "재시도해도 절대 성공할 수 없는 상태"로 판단해서 포기. 이후 로그인 이벤트나 탭 `visibilitychange`(방치 후 복귀)가 오면 카운터를 리셋하고 다시 기회를 줌
- **순수 네트워크 장애(서버 다운, 와이파이 끊김 등)는 회로차단기 대상이 아니라서 안 멈춤** — 30초 간격으로 계속 무한 재시도함(의도적: 서버가 나중에 살아나면 새로고침 없이 자동 복구돼야 함)
- 즉 "무한 재시도를 없앴다"가 아니라, **"영원히 실패할 게 뻔한 경우(인증)만 멈추고, 언젠가 성공할 수도 있는 경우(네트워크)는 느려지면서 계속 시도한다"**로 구분한 것

### 검증 상태 (2026-09-17)
직접 확인됨(Network 탭, WS 필터): 로그인 시 `/ws` `101` 정상 연결 / 화면 전환해도 연결 유지되고 새 `/ws` 안 뜸(F) / 로그아웃 시 연결 종료(C) / 재로그인 시 새 `/ws`로 재연결(C). 재현이 어려운 시나리오(B의 토큰 갱신 경로, D의 백오프, E의 회로차단+토스트, 서버 재기동 자동복구)는 `@stomp/stompjs` 소스 확인 기반 논리 검증만 함 — 실측은 배포 후 백엔드 진단 로그로 확인 예정.

### 적용 위치
- `frontend/src/features/stock/api/socketClient.ts`

## 2026-09-16 버그: WebSocket 끊기면 주문 폼이 영구히 잠김

### 증상
배포 서버 장애(백엔드 502, WebSocket 연결 끊김) 상황에서 스크린샷 제보: 종목 상세 화면에서 주문 가능 자산은 정상 표시되는데 수량 스테퍼(`-`/`+1`/`+10`/`최대`)를 눌러도 반응이 없고 "매수하기" 버튼도 비활성 상태로 안 풀림.

### 원인
`OrderForm.tsx`의 체결 결과 처리 구조상, "매수하기"를 누르면 `placeOrder()`로 주문을 접수한 뒤 `submitting`을 `true`로 바꾸고, **체결/거부 결과는 오직 WebSocket 구독(`subscribeOrderResults`)으로만** 받아서 `submitting`을 다시 `false`로 되돌리는 구조였음. WebSocket 연결이 끊긴 상태(배포 서버 장애 등)에서는 결과 이벤트가 영영 오지 않아 `submitting`이 `true`로 고정되고, 수량 버튼·제출 버튼이 전부 `disabled={submitting}`이라 새로고침 전까지 폼 전체가 잠겨버림. 타임아웃/폴백이 전혀 없던 게 근본 원인.

### 해결
`OrderForm.tsx`에 15초(`ORDER_RESULT_TIMEOUT_MS`) 타임아웃 추가:
- 주문 접수 시 타이머를 같이 걸어두고, 타이머가 먼저 끝나면 `submitting`/`pendingOrderId`를 강제로 초기화하고 "체결 결과를 받지 못했어요. 네트워크 상태를 확인하고 다시 시도해주세요." 에러 토스트를 띄움.
- 실제 체결/거부 이벤트가 먼저 도착하면 그 타이머를 `clearTimeout`으로 취소하고 기존 로직(성공/거부 토스트, `onFilled` 콜백) 그대로 수행.
- effect cleanup(재렌더·언마운트) 시에도 타이머와 구독을 함께 정리해 누수 방지.

### 남은 한계
- 이건 "새로고침 없이도 15초 뒤엔 재시도 가능"하게 만드는 완화책이지, WebSocket 재연결 자체를 고치는 건 아님. 근본적으로는 `socketClient.ts`의 재연결 로직이나 배포 서버 안정성 쪽을 봐야 함.
- 타임아웃이 지나 주문이 "실패"로 처리돼도, 실제로는 서버에서 주문이 체결됐을 가능성을 배제할 수 없음(REST 접수는 성공했는데 WS만 끊긴 경우). 재시도 전에 보유 종목/거래내역을 한 번 확인하는 걸 권장.

### 적용 위치
- `frontend/src/features/stock/components/OrderForm.tsx` — 체결 결과 대기 `useEffect`에 타임아웃 추가

## 2026-09-15 라이브러리 선택: 토스트 알림 — `react-hot-toast`

### 배경
매수/매도 체결·거부 시 화면 우상단에 토스트 알림을 띄우기로 함 (`OrderForm.tsx`). 프로젝트에 토스트 라이브러리가 없어서 새로 골라야 했음.

### 왜 `react-hot-toast`인가
- **가볍다**: 번들 크기가 약 5kb 수준으로 작음. 이번 요구사항(체결/거부 알림 몇 줄 띄우는 것)에 비해 무거운 라이브러리가 필요하지 않았음.
- **API가 단순하다**: 앱 루트에 `<Toaster position="top-right" />` 하나만 마운트하면, 이후로는 어디서든 `toast.success(...)` / `toast.error(...)`만 호출하면 됨. 별도 CSS 파일 import가 필요 없음(`react-toastify`는 `import 'react-toastify/dist/ReactToastify.css'`가 필요).
- **문자열뿐 아니라 JSX도 그대로 받는다**: 체결 메시지를 두 줄로 나눠야 했는데(`{종목명} {수량}주를 {체결가}원에` / `매수·매도 체결했어요.`), `toast.success(<>{line1}<br/>{line2}</>)`처럼 JSX를 바로 넘길 수 있어서 추가 설정 없이 해결됨.
- **기존 컨벤션과의 충돌 없음**: 프로젝트에 `react-toastify` 등 다른 토스트 라이브러리가 이미 쓰이고 있지 않아서(확인함), 어느 쪽을 골라도 기존 컨벤션을 깨는 건 아니었음.

### 대안: `react-toastify`
기능은 더 많음(진행바, 다양한 트랜지션, 여러 컨테이너 지정 등). 다만 이번 요구사항엔 그 정도 기능이 필요 없었고, CSS 파일을 따로 import해야 하는 번거로움이 있어 제외함. **강하게 배제할 이유가 있던 건 아니고**, 팀에서 `react-toastify`를 선호하면 지금이라도 교체 가능한 수준의 가벼운 선택이었음.

### 적용 위치
- `frontend/src/app/App.tsx` — `<Toaster position="top-right" />` 마운트 (앱 전역, 라우트 이동에 영향 안 받도록 `QueryClientProvider` 바로 아래)
- `frontend/src/features/stock/components/OrderForm.tsx` — 체결 성공(`toast.success`), 거부(`toast.error`), 주문 접수 실패(`toast.error`) 시점에 호출
