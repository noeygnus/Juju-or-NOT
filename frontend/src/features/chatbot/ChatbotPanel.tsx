import { useEffect, useRef, useState } from "react";
import toast from "react-hot-toast";
import { getAuthSession, isSessionUsable } from "../auth/authStorage";
import {
    deleteAllConversations,
    deleteConversation,
    getConversationMessages,
    getConversations,
    sendChatMessage,
    subscribeChatResponses,
    type ChatFrame,
    type Conversation,
    type ConversationDetail,
} from "./api/chatbot";
import "./ChatbotPanel.css";

interface ChatbotPanelProps {
    prefill: string;
    onClose: () => void;
}

interface Message {
    id: string;
    role: "user" | "bot";
    text: string;
    sources?: string | null;
    timeLabel: string;
    status?: "loading" | "error";
}

interface PendingRequest {
    requestId: string;
    conversationId: number | null;
    query: string;
}

/** 로딩/에러 말풍선 id. 요청마다 고유해야 두 요청의 말풍선이 서로 섞이지 않는다. */
function pendingMessageId(requestId: string): string {
    return `pending-${requestId}`;
}

function formatTimeLabel(date: Date): string {
    return `${String(date.getHours()).padStart(2, "0")}:${String(date.getMinutes()).padStart(2, "0")}`;
}

function isoTimeLabel(iso: string): string {
    return formatTimeLabel(new Date(iso));
}

/** 메시지 타임스탬프용 "YYYY.MM.DD HH:mm" 형식. 사이드바 "최근 대화" 시각(시:분만)과는 별개다. */
function formatDateTimeLabel(date: Date): string {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, "0");
    const day = String(date.getDate()).padStart(2, "0");
    return `${year}.${month}.${day} ${formatTimeLabel(date)}`;
}

function nowDateTimeLabel(): string {
    return formatDateTimeLabel(new Date());
}

function isoDateTimeLabel(iso: string): string {
    return formatDateTimeLabel(new Date(iso));
}

function toMessages(detail: ConversationDetail): Message[] {
    return detail.messages.map((message) => ({
        id: `msg-${message.messageId}`,
        role: message.role === "USER" ? "user" : "bot",
        text: message.content,
        sources: message.source,
        timeLabel: isoDateTimeLabel(message.createdAt),
    }));
}

export function ChatbotPanel({ prefill, onClose }: ChatbotPanelProps) {
    const [conversations, setConversations] = useState<Conversation[]>([]);
    const [activeConversationId, setActiveConversationId] = useState<number | null>(null);
    const [messages, setMessages] = useState<Message[]>([]);
    const [input, setInput] = useState(() => prefill);
    const [isSending, setIsSending] = useState(false);
    const [isHistoryOpenOnMobile, setIsHistoryOpenOnMobile] = useState(false);
    const [expandedSourceIds, setExpandedSourceIds] = useState<Set<string>>(new Set());
    const listEndRef = useRef<HTMLDivElement>(null);
    const activeConversationIdRef = useRef<number | null>(null);
    const pendingRef = useRef<PendingRequest | null>(null);

    useEffect(() => {
        activeConversationIdRef.current = activeConversationId;
    }, [activeConversationId]);

    useEffect(() => {
        listEndRef.current?.scrollIntoView({ block: "end" });
    }, [messages]);

    const openConversation = (conversation: Conversation) => {
        pendingRef.current = null;
        setIsSending(false);
        setActiveConversationId(conversation.conversationId);
        getConversationMessages(conversation.conversationId)
            .then((detail) => setMessages(toMessages(detail)))
            .catch(() => {
                toast.error("대화 내용을 불러오지 못했어요.");
                setMessages([]);
            });
    };

    useEffect(() => {
        // 목록만 채워서 사이드바에 보여준다 — 패널을 열 때마다 항상 새 대화로 시작하고,
        // 지난 대화는 사용자가 "최근 대화"에서 직접 눌러야 열리게 한다.
        getConversations()
            .then((list) => {
                setConversations(list);
            })
            .catch(() => {
                // 목록 조회 실패는 "새 대화" 화면으로 조용히 대체한다 — 질문/응답 흐름 자체는 영향받지 않는다.
            });
    }, []);

    useEffect(() => {
        return subscribeChatResponses((frame: ChatFrame) => {
            const pending = pendingRef.current;
            if (!pending || frame.requestId !== pending.requestId) return;

            if (frame.type === "START") {
                if (activeConversationIdRef.current === null) {
                    setActiveConversationId(frame.conversationId);
                }
                return;
            }

            const bubbleId = pendingMessageId(pending.requestId);

            if (frame.type === "DONE") {
                setMessages((prev) =>
                    prev.map((message) =>
                        message.id === bubbleId
                            ? {
                                  id: `msg-${frame.messageId}`,
                                  role: "bot",
                                  text: frame.content,
                                  sources: frame.source,
                                  timeLabel: isoDateTimeLabel(frame.createdAt),
                              }
                            : message,
                    ),
                );
                setIsSending(false);
                pendingRef.current = null;
                getConversations().then(setConversations).catch(() => {});
                return;
            }

            // ERROR — 연결은 유지된 채로 이번 요청만 실패한 경우. 재시도할 수 있게 pendingRef는 남겨둔다.
            setMessages((prev) =>
                prev.map((message) =>
                    message.id === bubbleId
                        ? { ...message, text: frame.message, status: "error" }
                        : message,
                ),
            );
            setIsSending(false);
            toast.error(frame.message);
        });
    }, []);

    const sendQuestion = (question: string) => {
        const trimmed = question.trim();
        if (!trimmed || isSending) return;

        if (!isSessionUsable(getAuthSession())) {
            toast.error("로그인 후 이용할 수 있어요.");
            return;
        }

        const timeLabel = nowDateTimeLabel();
        const requestId = crypto.randomUUID();
        const userMessage: Message = { id: `user-${Date.now()}`, role: "user", text: trimmed, timeLabel };
        const loadingMessage: Message = {
            id: pendingMessageId(requestId),
            role: "bot",
            text: "답변을 생성하고 있어요...",
            timeLabel,
            status: "loading",
        };

        // 이전 요청이 에러로 끝난 채 남아있으면, 그 말풍선의 "다시 시도"는 더 이상 pendingRef를 가리키지
        // 않으므로(아래에서 덮어씀) 눌러도 동작할 수 없다 — 버튼만 죽은 채 남지 않도록 status를 지운다.
        setMessages((prev) => [
            ...prev.map((message) => (message.status === "error" ? { ...message, status: undefined } : message)),
            userMessage,
            loadingMessage,
        ]);
        setInput("");
        setIsSending(true);

        const conversationId = activeConversationIdRef.current;
        sendChatMessage({ conversationId, query: trimmed, requestId });
        pendingRef.current = { requestId, conversationId, query: trimmed };
    };

    const handleRetry = () => {
        const pending = pendingRef.current;
        if (!pending || isSending) return;

        const bubbleId = pendingMessageId(pending.requestId);
        setMessages((prev) =>
            prev.map((message) =>
                message.id === bubbleId
                    ? { ...message, text: "답변을 생성하고 있어요...", status: "loading" }
                    : message,
            ),
        );
        setIsSending(true);
        sendChatMessage({ conversationId: pending.conversationId, query: pending.query, requestId: pending.requestId });
    };

    const handleSelectHistory = (conversation: Conversation) => {
        openConversation(conversation);
        setIsHistoryOpenOnMobile(false);
    };

    const handleNewChat = () => {
        pendingRef.current = null;
        setIsSending(false);
        setActiveConversationId(null);
        setMessages([]);
        setIsHistoryOpenOnMobile(false);
    };

    const handleDeleteHistory = (conversation: Conversation, event: React.MouseEvent) => {
        event.stopPropagation();
        deleteConversation(conversation.conversationId)
            .then(() => {
                setConversations((prev) => prev.filter((item) => item.conversationId !== conversation.conversationId));
                if (activeConversationIdRef.current === conversation.conversationId) handleNewChat();
            })
            .catch(() => toast.error("대화 삭제에 실패했어요."));
    };

    const handleClearHistory = () => {
        deleteAllConversations()
            .then(() => {
                setConversations([]);
                handleNewChat();
            })
            .catch(() => toast.error("대화 삭제에 실패했어요."));
    };

    const toggleSources = (messageId: string) => {
        setExpandedSourceIds((prev) => {
            const next = new Set(prev);
            if (next.has(messageId)) next.delete(messageId);
            else next.add(messageId);
            return next;
        });
    };

    return (
        <div className="chatbot-panel__overlay" role="dialog" aria-label="AI 챗봇 투투">
            <div className="chatbot-panel">
                <button type="button" className="chatbot-panel__close" onClick={onClose} aria-label="챗봇 닫기">
                    ×
                </button>
                <button
                    type="button"
                    className="chatbot-panel__history-toggle"
                    onClick={() => setIsHistoryOpenOnMobile((current) => !current)}
                >
                    ☰ 대화 목록
                </button>

                <aside className={`chatbot-panel__sidebar${isHistoryOpenOnMobile ? " is-open" : ""}`}>
                    <div className="chatbot-panel__bot-intro">
                        <img className="chatbot-panel__bot-avatar" src="/assets/chatbot/chatbot.png" alt="" aria-hidden="true" />
                        <div>
                            <strong>투투</strong>
                            <p>투자의 궁금증, 투투에게 물어보세요!</p>
                        </div>
                    </div>

                    <button type="button" className="chatbot-panel__new-chat" onClick={handleNewChat}>
                        + 새 대화하기
                    </button>

                    <div className="chatbot-panel__history-header">
                        <span>최근 대화</span>
                        {conversations.length > 0 && (
                            <button type="button" onClick={handleClearHistory}>
                                전체 삭제
                            </button>
                        )}
                    </div>
                    <ul className="chatbot-panel__history-list">
                        {conversations.length === 0 && <li className="chatbot-panel__history-empty">대화 기록이 없어요.</li>}
                        {conversations.map((conversation) => (
                            <li key={conversation.conversationId} className="chatbot-panel__history-row">
                                <button
                                    type="button"
                                    className={`chatbot-panel__history-item${conversation.conversationId === activeConversationId ? " is-active" : ""}`}
                                    onClick={() => handleSelectHistory(conversation)}
                                >
                                    <span>{conversation.title}</span>
                                    <span className="chatbot-panel__history-time">{isoTimeLabel(conversation.updatedAt)}</span>
                                </button>
                                <button
                                    type="button"
                                    className="chatbot-panel__history-delete"
                                    aria-label="이 대화 삭제"
                                    onClick={(event) => handleDeleteHistory(conversation, event)}
                                >
                                    ×
                                </button>
                            </li>
                        ))}
                    </ul>

                    <div className="chatbot-panel__help">
                        <p className="chatbot-panel__help-title">
                            <img className="chatbot-panel__help-icon" src="/assets/chatbot/light.png" alt="" aria-hidden="true" /> 도움말
                        </p>
                        <p>주식, 뉴스, 시장 지표 등에 대해 언제든지 질문해 보세요. 투투가 쉽게 알려드려요!</p>
                    </div>
                </aside>

                <div className="chatbot-panel__main">
                    <div className="chatbot-panel__messages">
                        {messages.length === 0 && <p className="chatbot-panel__placeholder">궁금한 걸 물어보세요!</p>}
                        {messages.map((message) => {
                            const sourceList = message.sources ? message.sources.split(", ") : [];
                            const isSourcesExpanded = expandedSourceIds.has(message.id);
                            return (
                            <div
                                key={message.id}
                                className={`chatbot-panel__message chatbot-panel__message--${message.role}`}
                            >
                                {message.role === "bot" && (
                                    <img className="chatbot-panel__avatar" src="/assets/chatbot/chatbot_talk.png" alt="" aria-hidden="true" />
                                )}
                                <div className="chatbot-panel__bubble">
                                    {message.status === "loading" ? (
                                        <span className="chatbot-panel__typing" role="status" aria-label={message.text}>
                                            <span className="chatbot-panel__typing-dot" />
                                            <span className="chatbot-panel__typing-dot" />
                                            <span className="chatbot-panel__typing-dot" />
                                        </span>
                                    ) : (
                                        <p className="chatbot-panel__text">{message.text}</p>
                                    )}
                                    {sourceList.length > 0 && (
                                        <div className="chatbot-panel__sources">
                                            <div className="chatbot-panel__sources-row">
                                                <span className="chatbot-panel__sources-text">{sourceList[0]}</span>
                                                {sourceList.length > 1 && (
                                                    <button
                                                        type="button"
                                                        className="chatbot-panel__sources-toggle"
                                                        onClick={() => toggleSources(message.id)}
                                                        aria-expanded={isSourcesExpanded}
                                                    >
                                                        {isSourcesExpanded ? "접기" : "더보기"}
                                                    </button>
                                                )}
                                            </div>
                                            {isSourcesExpanded && sourceList.length > 1 && (
                                                <div className="chatbot-panel__sources-extra">
                                                    {sourceList.slice(1).map((source) => (
                                                        <span key={source}>{source}</span>
                                                    ))}
                                                </div>
                                            )}
                                        </div>
                                    )}
                                    {message.status === "error" && (
                                        <button type="button" className="chatbot-panel__retry" onClick={handleRetry}>
                                            다시 시도
                                        </button>
                                    )}
                                    <span className="chatbot-panel__time">{message.timeLabel}</span>
                                </div>
                            </div>
                            );
                        })}
                        <div ref={listEndRef} />
                    </div>

                    <form
                        className="chatbot-panel__input-row"
                        onSubmit={(event) => {
                            event.preventDefault();
                            sendQuestion(input);
                        }}
                    >
                        <input
                            type="text"
                            value={input}
                            onChange={(event) => setInput(event.target.value)}
                            placeholder="메시지를 입력하세요..."
                            aria-label="챗봇 질문 입력"
                        />
                        <button type="submit" aria-label="전송" disabled={!input.trim() || isSending}>
                            ➤
                        </button>
                    </form>
                    <p className="chatbot-panel__disclaimer">
                        ⓘ 투투가 제공하는 정보는 참고용이며, 투자 판단은 본인의 책임입니다.
                    </p>
                </div>
            </div>
        </div>
    );
}
