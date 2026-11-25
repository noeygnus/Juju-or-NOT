# Plan — 챗봇 API 연동 (S15P21A401-335)

브랜치: `feature/front/S15P21A401-335-chatbot-api`
Jira: `S15P21A401-335` (브랜치명 기준 추정)
참고: Notion "API 명세서" 도메인=`chatbot` 5개 페이지(엔드포인트 목록 + 요청/응답/에러 전문 확인함). 특히 `/user/queue/chat` 페이지에 **프론트 구현 가이드(4단계, 파일/함수명까지 명시)**가 이미 있어 이를 기반으로 계획을 세움.

## 목표
`src/features/chatbot/`의 mock Q&A(`QA_TEMPLATES`, `askChatbot()`)를 실제 백엔드 API(STOMP 대화 + REST 대화 목록/상세/삭제)로 교체한다.

## API 계약 요약 (Notion에서 직접 확인)
- STOMP: `SEND /app/chat`(질문 전송), `SUBSCRIBE /user/queue/chat`(응답: `START`→`DONE` 또는 `ERROR`). 인증은 CONNECT 프레임에서 1회. `requestId`(UUID)로 요청-응답 매칭 + 멱등(중복 전송해도 답변 중복 생성 안 함)
- REST: `GET /api/v1/chat/conversations`(목록, `limit` 쿼리 선택), `GET /api/v1/chat/conversations/{id}/messages`(상세), `DELETE /api/v1/chat/conversations`(전체 삭제), `DELETE /api/v1/chat/conversations/{id}`(개별 삭제)
- 에러 두 경로: (A) `/user/queue/chat`의 `type:"ERROR"` 앱 프레임(연결 유지, `requestId`로 매칭, `INVALID_MESSAGE`/`CONVERSATION_NOT_FOUND`/`CONVERSATION_ACCESS_DENIED`/`CHATBOT_UNAVAILABLE`/`CHATBOT_BUSY`/`INTERNAL_SERVER_ERROR`) vs (B) STOMP 프로토콜 `ERROR`(연결 종료, `UNAUTHORIZED`) — (B)는 이미 `socketClient.ts`의 `onStompError`가 처리 중이라 건드리지 않음

## 배경 조사
- `stock/api/socketClient.ts`엔 `subscribeTopic()`(SUBSCRIBE)만 있고 서버로 보내는 `publish`/`send`가 없음 → 이번에 추가 필요
- `chatbot/api/chatbot.ts`는 전부 mock(`QA_TEMPLATES` 키워드 매칭) — 실제 대화 API로 전면 교체
- `ChatbotPanel.tsx`의 "최근 대화"는 `getSeedHistory()`(하드코딩 5개)로 시작 — 실제 대화 목록 API로 교체
- `ChatbotButton.tsx`의 버튼이 `disabled={true}`로 하드코딩되어 있어 직접 클릭으로 못 엶(지금은 뉴스 상세의 커스텀 이벤트로만 열림) — 실 연동 완료 시점에 이 disable을 풀지 확인 필요할 것 같아 수정 파일에 포함(원치 않으면 빼도 됨)
- `subscribeTopic()`은 늦게 합류한 리스너에게 "마지막 수신값 재생" 캐시가 있음(`lastMessageByDestination`) — `/user/queue/chat`처럼 매 요청마다 다른 응답이 오는 destination에서는 패널을 껐다 켰을 때 예전 캐시된 DONE/ERROR가 재생될 수 있음. 우리 쪽 핸들러가 `requestId`로 매칭하므로(현재 진행 중인 요청이 없으면 무시) 실질적 부작용은 없다고 판단 — 별도 대응 안 함

## 수정 파일
1. **`stock/api/socketClient.ts`**
   - `publish(destination: string, body: unknown): void` 신규. `ensureClient()`로 연결 보장하고, 연결이 아직 안 됐으면 짧게 재시도(또는 연결 후 재전송)해서 유실을 막는다 — Notion 가이드 1단계 그대로
2. **`chatbot/api/chatbot.ts`** (전면 재작성)
   - 타입: `ChatFrame`(START/DONE/ERROR 유니온), `Conversation`, `ConversationDetail`, `ChatMessage`(`role: "USER" | "ASSISTANT"`)
   - `sendChatMessage({ conversationId, query, requestId? }): string` — STOMP SEND, `requestId` 반환(외부에서 주입 가능해서 재시도 시 재사용)
   - `subscribeChatResponses(onFrame: (frame: ChatFrame) => void): Unsubscribe` — `/user/queue/chat` 구독
   - `getConversations(limit?: number): Promise<Conversation[]>` — REST GET
   - `getConversationMessages(conversationId: number): Promise<ConversationDetail>` — REST GET
   - `deleteConversation(conversationId: number): Promise<void>` — REST DELETE
   - `deleteAllConversations(): Promise<{ deletedCount: number }>` — REST DELETE
   - mock(`QA_TEMPLATES`, `getSeedHistory`, `askChatbot`) 전부 제거
3. **`chatbot/ChatbotPanel.tsx`** (상태 머신 재작성)
   - 마운트 시 `/user/queue/chat` 구독 시작(언마운트 시 구독만 해제, 연결은 유지) + `getConversations()`로 "최근 대화" 로드
   - 대화 선택 시 `getConversationMessages()`로 상세 로드해서 `messages` 채움
   - 질문 전송: 낙관적 USER 메시지 추가 → `sendChatMessage()` → 진행 중인 `requestId` 보관 → `START` 수신 시 신규 대화였다면 응답의 `conversationId`를 저장(다음 질문부터 실어 보냄) → `DONE` 수신 시(`requestId` 매칭) ASSISTANT 메시지로 교체, `source`가 `null`이면 출처 UI 숨김 → `ERROR` 수신 시(`requestId` 매칭) 에러 토스트 + "재시도" 버튼(같은 `requestId` 재사용)
   - 로그인 세션 없으면(`isSessionUsable(getAuthSession())`가 false) 전송 막고 로그인 안내
   - "전체 삭제"/개별 삭제를 실제 `deleteAllConversations()`/`deleteConversation()` 호출로 교체, 성공 시 목록에서 제거
4. **`chatbot/ChatbotButton.tsx`**
   - 버튼의 `disabled={true}` 하드코딩 제거(직접 클릭으로도 챗봇을 열 수 있게)

## 이유
- STOMP SEND/SUBSCRIBE 구조를 그대로 따르는 이유: 백엔드가 답변 생성에 수초~수십 초 걸려 REST 동기 응답이 부적합하다고 명시되어 있고(Notion 문서), 기존 실시간 인프라(`socketClient.ts`)를 재사용하는 게 새 라이브러리 도입보다 자연스러움
- `requestId`를 프론트에서 `crypto.randomUUID()`로 생성하는 이유: 멱등키로 중복 답변 생성을 막고, 요청-응답을 매칭하기 위해(Notion 문서 명시, `#327`의 `orderId` 멱등키 패턴과 동일한 결)
- 재시도 시 같은 `requestId`를 재사용하는 이유: 서버가 멱등 처리하므로, "재시도" 버튼이 새 답변을 중복 생성하지 않으려면 필수

## 안 할 일
- 답변 스트리밍(`CHUNK`) — AI 서버가 동기 단건 응답이라 지원 안 함(`START`→`DONE` 2단계만 처리)
- 대화 목록 페이지네이션/커서 — Notion 문서에 "현재 단계 미적용"으로 명시됨
- `subscribeTopic`의 "마지막 값 재생" 캐시로 인한 재구독 시 stale 프레임 처리 — `requestId` 매칭으로 실질 문제 없다고 판단, 발견되면 후속 이슈로 처리
- 대화 제목 수정 기능 — 서버가 첫 질문으로 자동 설정, 별도 API 없음

## 테스트 방법
- `pnpm check`
- 로그인 상태에서 챗봇 열기 → 질문 전송 → 로딩(`START`) → 답변(`DONE`) 표시, 출처 있음/없음 케이스 둘 다 확인
- 새 대화(`conversationId` 없음) 첫 질문 → 응답으로 온 `conversationId`가 이후 같은 대화의 다음 질문에 실리는지
- 동일 질문 연타(멱등) → 답변이 중복 생성 안 되는지
- (재현 가능하면) 서버 에러 응답 시 `type:"ERROR"` 프레임 처리 확인, 재시도 버튼 동작 확인
- 로그아웃 상태에서 질문 시도 → 전송 막히고 로그인 안내 뜨는지
- "최근 대화" 목록이 실제 API 값으로 보이는지, 클릭 시 상세 메시지가 로드되는지
- 개별/전체 삭제가 실제 DELETE를 호출하고 목록에서 제거되는지
- `ChatbotButton` 직접 클릭으로 열리는지(다른 화면에서 이동해도 중복 없이 하나만 마운트되는지)

## 상태
```
implementation: complete
verification: eslint+tsc+build-nolog passed (baseline 6건 무관 에러 제외 신규 에러 없음), 브라우저 수동 확인 필요
commit: pending
next_task: 없음
```

## 세션 중 계획에서 조정한 것
- `ChatbotButton.tsx`의 `disabled={true}` 제거는 사용자 승인받아 그대로 진행함
- Notion 문서엔 "개별 삭제" API만 명세돼 있고 기존 UI엔 개별 삭제 버튼이 없었음 — API를 실제로 쓰기 위해 각 "최근 대화" 항목에 작은 삭제(×) 버튼을 새로 추가함(`chatbot-panel__history-delete`)

