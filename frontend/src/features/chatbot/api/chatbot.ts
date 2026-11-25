import { apiDelete, apiGet } from "../../stock/api/httpClient";
import { publish, subscribeTopic } from "../../stock/api/socketClient";

export type ChatRole = "USER" | "ASSISTANT";

export interface ChatMessage {
    messageId: number;
    role: ChatRole;
    content: string;
    source: string | null;
    createdAt: string;
}

export interface Conversation {
    conversationId: number;
    title: string;
    createdAt: string;
    updatedAt: string;
}

export interface ConversationDetail {
    conversationId: number;
    title: string;
    messages: ChatMessage[];
}

/** `/user/queue/chat` 응답 프레임. `START`(접수)→`DONE`(답변 완성) 또는 `ERROR`(도메인 오류, 연결 유지). */
export type ChatFrame =
    | { type: "START"; requestId: string; conversationId: number; messageId: number }
    | {
          type: "DONE";
          requestId: string;
          conversationId: number;
          messageId: number;
          content: string;
          source: string | null;
          createdAt: string;
      }
    | { type: "ERROR"; requestId: string; code: string; message: string };

interface SendChatMessageParams {
    conversationId?: number | null;
    query: string;
    /** 재시도 시 이전과 같은 값을 넘기면 서버가 멱등 처리한다(중복 답변 생성 안 됨). 생략하면 새로 생성. */
    requestId?: string;
}

/** 질문을 전송한다(`SEND /app/chat`). 생성/전달한 `requestId`를 반환한다 — 응답 프레임 매칭에 쓴다. */
export function sendChatMessage({ conversationId, query, requestId }: SendChatMessageParams): string {
    const resolvedRequestId = requestId ?? crypto.randomUUID();
    publish("/app/chat", {
        conversationId: conversationId ?? null,
        requestId: resolvedRequestId,
        query,
    });
    return resolvedRequestId;
}

/** 챗봇 응답(`/user/queue/chat`)을 구독한다. */
export function subscribeChatResponses(onFrame: (frame: ChatFrame) => void): () => void {
    return subscribeTopic<ChatFrame>("/user/queue/chat", onFrame);
}

/** 내 대화 목록을 최근 순으로 조회한다. */
export function getConversations(limit?: number): Promise<Conversation[]> {
    return apiGet<Conversation[]>("/api/v1/chat/conversations", limit !== undefined ? { limit } : undefined);
}

/** 특정 대화의 전체 메시지(시간순)를 조회한다. */
export function getConversationMessages(conversationId: number): Promise<ConversationDetail> {
    return apiGet<ConversationDetail>(`/api/v1/chat/conversations/${conversationId}/messages`);
}

/** 대화 하나를 삭제한다(하위 메시지도 함께 삭제됨). */
export function deleteConversation(conversationId: number): Promise<void> {
    return apiDelete(`/api/v1/chat/conversations/${conversationId}`);
}

/** 내 대화를 전부 삭제한다. */
export function deleteAllConversations(): Promise<{ deletedCount: number }> {
    return apiDelete<{ deletedCount: number }>("/api/v1/chat/conversations");
}
