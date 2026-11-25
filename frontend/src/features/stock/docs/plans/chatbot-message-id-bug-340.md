# Plan — 챗봇 로딩/에러 말풍선 ID 충돌 버그 수정 (S15P21A401-340)

브랜치: `fix/front/S15P21A401-340-chatbot-message-bug`
Jira: `S15P21A401-340` (사용자가 코드 리뷰로 직접 발견해 리포트)

## 배경 (사용자 리포트, 코드로 확인 완료)
`ChatbotPanel.tsx`의 로딩 말풍선 id가 `PENDING_BOT_MESSAGE_ID = "pending-bot"` 고정 상수(`:37`)라 요청을 구분하지 못한다.

1. 질문 전송 → 로딩 말풍선(id=`pending-bot`) 추가 (`:172-181`)
2. `ERROR` 프레임 수신 → 그 말풍선을 `status: "error"`로 바꾸되 id는 그대로 유지 (`:150-156`, 재시도 버튼용)
3. 사용자가 이어서 새 질문 전송 → **같은 id(`pending-bot`)로 새 로딩 말풍선이 또 추가됨** (`:172-181`) → 리스트에 `pending-bot`이 2개 (React key 중복도 동반)
4. 새 요청의 `DONE` 프레임 수신 → `prev.map(m => m.id === PENDING_BOT_MESSAGE_ID ? 답변 : m)` (`:130-141`)가 **두 메시지 모두** 치환 → 옛 에러 말풍선 자리(질문 위)와 새 로딩 자리(질문 아래) 양쪽에 같은 답변이 찍힘 — 스크린샷 증상과 일치

부수 버그: 에러 말풍선의 "다시 시도"(`handleRetry`, `:190-203`)는 `pendingRef.current`를 읽는데, 새 질문을 보내면 `pendingRef.current`가 새 요청 정보로 덮어써진다(`:187`). 그래서 **옛(에러) 말풍선의 "다시 시도"를 눌러도 새 질문이 재전송**된다.

## 목표
- 로딩/에러 말풍선 id를 요청별로 고유하게 만들어 두 요청이 같은 id를 공유하지 않게 한다.
- 새 질문을 보낼 때 이전 에러 말풍선의 "다시 시도" 액션을 무효화해서, 더 이상 유효하지 않은 `pendingRef`를 참조하지 못하게 한다.

## 수정 파일
1. **`chatbot/ChatbotPanel.tsx`**
   - `PENDING_BOT_MESSAGE_ID` 상수 제거, 대신 `pendingMessageId(requestId: string) => \`pending-${requestId}\`` 헬퍼 추가
   - `sendQuestion`: `sendChatMessage()` 호출 전에 `requestId`를 직접 생성(`crypto.randomUUID()`)해서 `loadingMessage.id = pendingMessageId(requestId)`로 미리 확정한 뒤, `sendChatMessage({ ..., requestId })`로 그 값을 그대로 넘긴다(서버가 프레임에 실어 돌려주는 `requestId`와 일치시키기 위해 — API가 이미 `requestId` 파라미터를 지원함, `api/chatbot.ts:49`)
   - `sendQuestion`의 `setMessages` 갱신 시, 새 메시지를 추가하기 전에 **기존 메시지 중 `status === "error"`인 것들의 `status`를 제거**해서 재시도 버튼을 없앤다(그 요청은 더 이상 `pendingRef`로 추적되지 않으므로 재시도 자체가 불가능해짐 — 버튼만 남아있으면 부수 버그 재발)
   - `subscribeChatResponses` 핸들러(`START`/`DONE`/`ERROR`)에서 `message.id === PENDING_BOT_MESSAGE_ID` 비교를 전부 `message.id === pendingMessageId(pending.requestId)`로 교체
   - `handleRetry`: 동일하게 `pendingMessageId(pending.requestId)`로 매칭. (재시도는 같은 `requestId`를 재사용하므로 id는 그대로 유지됨 — 서버 멱등 처리와도 일치)

## 이유
- id를 `pending-${requestId}`로 만들면 요청마다 유일해져서, 오래된 에러 말풍선과 새 로딩 말풍선이 절대 같은 id를 갖지 않는다 → `DONE`/`ERROR` 매칭이 항상 "그 요청을 보낸" 말풍선 하나만 정확히 찾는다.
- `requestId`를 `sendChatMessage` 호출 전에 미리 생성하는 이유: 로딩 말풍선을 화면에 먼저 그려야 하는데(비동기 응답 오기 전), id를 나중에(응답에서) 알면 그 사이 매칭할 방법이 없다. 이미 API가 `requestId`를 외부에서 주입받아 그대로 SEND에 실어보내는 구조라(`api/chatbot.ts:49`, 재시도 멱등용으로 원래 있던 기능) 그대로 재사용하면 된다.
- 새 질문 전송 시 이전 에러 말풍선의 `status`를 지우는 이유: `pendingRef`는 한 번에 하나의 요청만 추적하므로, 새 요청이 시작되는 순간 이전 에러는 더 이상 재시도할 수 없는 상태가 된다. 이걸 화면(재시도 버튼)에도 반영해야 "죽은 버튼"이 안 남는다. (텍스트/에러 문구 자체는 기록으로 남기고, `status`만 지워 버튼만 사라지게 함)

## 안 할 일
- 에러 메시지 자체를 지우거나 대화 목록에서 숨기는 것(사용자가 뭘 물었다가 실패했는지 기록은 남겨야 함)
- 서버 쪽 `requestId` 검증/멱등 로직 변경 (이미 지원되는 파라미터를 프론트에서 더 일찍 생성해서 넘기는 것뿐, 계약 변경 없음)
- 여러 요청 동시 전송(멀티 pending) 허용 — 여전히 `isSending`으로 한 번에 하나만 보내는 기존 제약 유지, 이번엔 "에러 후 하나 더 보낼 수 있는" 기존 흐름에서 id 충돌만 고친다

## 테스트 방법
- `pnpm check` (baseline 대비 신규 에러 없는지)
- 정상 질문 → 로딩 → 답변 정상 표시 (기존 흐름 회귀 없음)
- 질문 전송 후 서버가 `ERROR` 프레임을 보내는 상황 재현(네트워크 차단 등) → 에러 말풍선 + "다시 시도" 버튼 → 그 상태에서 **새 질문**을 보냄 → 에러 말풍선의 "다시 시도" 버튼이 사라지는지, 새 질문의 로딩 말풍선이 별도로 뜨는지, 새 질문의 `DONE`이 새 로딩 말풍선에만 답변을 채우는지(에러 말풍선 자리는 그대로 에러로 남는지)
- 에러 직후 바로 "다시 시도" 클릭(새 질문 보내기 전) → 같은 `requestId`로 재전송되고 정상 동작하는지(기존 재시도 흐름 회귀 없음)

## 상태
```
implementation: complete
verification: eslint+tsc passed (baseline 6건 무관 에러 제외 신규 에러 없음, ChatbotPanel.tsx 단독 lint 클린). 브라우저 수동 확인 필요(에러 재현 → 다시 시도 버튼 사라짐 확인 등)
commit: pending
next_task: 없음
```
