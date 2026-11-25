import { Client, ReconnectionTimeMode, type IMessage, type StompSubscription } from "@stomp/stompjs";
import toast from "react-hot-toast";
import { clearAuthSession, getAuthSession, isSessionUsable } from "../../auth/authStorage";
import { refreshAccessToken } from "../../auth/authApi";

type Listener = (payload: unknown) => void;
type Unsubscribe = () => void;

let client: Client | null = null;
const listenersByDestination = new Map<string, Set<Listener>>();
const brokerSubscriptions = new Map<string, StompSubscription>();
// 연결이 아직 안 됐을 때 publish()가 호출되면 여기 쌓아뒀다가, onConnect에서 순서대로 흘려보낸다.
const pendingPublishes: { destination: string; body: unknown }[] = [];
// destination별 마지막 수신 값. 이미 다른 컴포넌트가 구독 중인 destination에 뒤늦게 합류하는
// 리스너는 브로커에 새 SUBSCRIBE를 안 보내므로(아래 subscribeOnBroker), 다음 브로드캐스트가 올 때까지
// 아무 값도 못 받는다 — 특히 "구독 시점에 스냅샷 1회"를 주는 destination(예: /app/topic/news/market-briefing)에서
// 늦게 합류한 리스너가 스냅샷을 영영 못 받는 문제가 됨. 그래서 마지막 값을 캐시해뒀다가 새 리스너에게 즉시 재생한다.
const lastMessageByDestination = new Map<string, unknown>();

const BASE_RECONNECT_DELAY = 3000;
const MAX_RECONNECT_DELAY = 30000;
const MAX_CONSECUTIVE_ERRORS = 5;
let consecutiveErrors = 0;

function resolveBrokerUrl(): string {
    const base = import.meta.env.VITE_WS_BASE_URL as string | undefined;
    if (base) return `${base.replace(/\/$/, "")}/ws`;
    const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
    return `${protocol}//${window.location.host}/ws`;
}

function buildConnectHeaders(): Record<string, string> {
    const session = getAuthSession();
    return session ? { Authorization: `Bearer ${session.accessToken}` } : {};
}

/** 실시간 연결에 쓸 수 있는 로그인 및 미만료 세션인지 확인한다. */
function canConnect(): boolean {
    return isSessionUsable(getAuthSession());
}

function flushPendingPublishes() {
    if (!client?.connected) return;
    while (pendingPublishes.length > 0) {
        const pending = pendingPublishes.shift()!;
        client.publish({ destination: pending.destination, body: JSON.stringify(pending.body) });
    }
}

function subscribeOnBroker(destination: string) {
    if (!client || brokerSubscriptions.has(destination)) return;
    const subscription = client.subscribe(destination, (message: IMessage) => {
        const payload = JSON.parse(message.body) as unknown;
        lastMessageByDestination.set(destination, payload);
        listenersByDestination.get(destination)?.forEach((listener) => listener(payload));
    });
    brokerSubscriptions.set(destination, subscription);
}

/** 연결을 완전히 종료한다(자동 재연결도 멈춤). 재시도 대상인 구독 목록(`listenersByDestination`)은 그대로 둔다. */
function stopClient() {
    if (client) {
        void client.deactivate();
        client = null;
    }
    brokerSubscriptions.clear();
}

/** 대기 중인 구독자가 있고 지금 연결이 없는데 연결 가능한 상태면 다시 시도한다. */
function retryIfPending() {
    if (!client && listenersByDestination.size > 0 && canConnect()) {
        ensureClient();
    }
}

function ensureClient(): Client | null {
    if (client) return client;

    // 유효한 세션이 없으면 아예 연결하지 않는다 — 익명/만료 토큰으로 CONNECT를 반복 시도하며
    // 서버에게 계속 거부당하는 churn의 근본 원인이었다.
    if (!canConnect()) return null;

    // 아래 콜백들이 "내가 여전히 현재 활성 client인지"(=stale closure가 아닌지) 확인하는 데 쓴다.
    // 로그아웃→로그인처럼 stopClient() 직후 곧바로 재연결이 일어나면, 이전 인스턴스의 close/error
    // 이벤트가 뒤늦게 도착해서 새 인스턴스의 구독 상태를 잘못 건드릴 수 있어 이를 방지한다.
    const newClient: Client = new Client({
        brokerURL: resolveBrokerUrl(),
        connectHeaders: buildConnectHeaders(),
        reconnectDelay: BASE_RECONNECT_DELAY,
        reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
        maxReconnectDelay: MAX_RECONNECT_DELAY,

        // 매 (재)연결 시도 직전 호출된다(비동기 허용 — stomp.js가 await함).
        // 세션이 없어졌으면 연결을 취소하고, 만료된 토큰이면 재연결 전에 갱신을 시도해서
        // "오래된 토큰으로 영원히 재연결을 시도하다 매번 거부당하는" 것을 막는다.
        beforeConnect: async () => {
            const session = getAuthSession();
            if (!session) {
                stopClient();
                return;
            }
            if (!isSessionUsable(session)) {
                try {
                    await refreshAccessToken();
                } catch {
                    // 리프레시가 실제로 실패했다는 확실한 증거가 있는 경우라, E(회로차단기)와 달리
                    // "재로그인이 필요하다"고 단정해도 된다. 로컬 세션도 정리해서 다음 REST 요청/
                    // ProtectedRoute가 곧바로 로그아웃 상태로 판정하게 한다.
                    stopClient();
                    clearAuthSession();
                    toast.error("세션이 만료되어 로그아웃되었습니다. 다시 로그인해 주세요.");
                    return;
                }
            }
            if (client) client.connectHeaders = buildConnectHeaders();
        },

        onConnect: () => {
            if (client !== newClient) return;
            consecutiveErrors = 0;
            for (const destination of listenersByDestination.keys()) {
                subscribeOnBroker(destination);
            }
            flushPendingPublishes();
        },

        // 서버가 CONNECT를 거부(이 앱에서는 사실상 인증 실패)한 경우. 순수 네트워크 끊김과 달리
        // 재시도해도 성공할 수 없는 상태이므로, 연속으로 반복되면 재연결 자체를 멈춘다.
        onStompError: (frame) => {
            if (client !== newClient) return;
            console.error("[socketClient] STOMP error", frame.headers, frame.body);
            consecutiveErrors += 1;
            if (consecutiveErrors >= MAX_CONSECUTIVE_ERRORS) {
                stopClient();
                toast.error("실시간 연결이 끊겼어요. 새로고침 후 다시 시도해 주세요.");
            }
        },
        onWebSocketError: (event) => {
            console.error("[socketClient] WebSocket error", event);
        },
        // 연결이 끊기면 브로커 구독 북마크를 지운다 — 안 그러면 재연결에 성공해도
        // "이미 구독중"이라고 착각해서 실제로는 아무 것도 다시 구독하지 않는다.
        onWebSocketClose: (event) => {
            console.warn("[socketClient] WebSocket closed", event.code, event.reason);
            if (client === newClient) brokerSubscriptions.clear();
        },
    });
    client = newClient;
    newClient.activate();
    return newClient;
}

/** 종목 실시간 시세(`/topic/stocks/prices`, `/topic/stocks/{stockId}/price`)나 체결 결과(`/user/queue/orders`)를 구독한다. */
export function subscribeTopic<T>(destination: string, onMessage: (payload: T) => void): Unsubscribe {
    if (!listenersByDestination.has(destination)) listenersByDestination.set(destination, new Set());
    const listener = onMessage as Listener;
    listenersByDestination.get(destination)!.add(listener);

    const activeClient = ensureClient();   // 세션이 없으면 null — 로그인/네트워크 회복 시 재시도됨
    if (activeClient?.connected) subscribeOnBroker(destination);

    // 이 destination에 이미 다른 리스너가 있어 브로커 재구독이 안 일어난 경우, 마지막으로 받은 값을
    // 새 리스너에게 즉시 재생해준다(다음 브로드캐스트까지 무한정 기다리지 않도록).
    if (lastMessageByDestination.has(destination)) {
        const cached = lastMessageByDestination.get(destination);
        queueMicrotask(() => listener(cached));
    }

    return () => {
        const listeners = listenersByDestination.get(destination);
        listeners?.delete(listener);
        if (listeners && listeners.size === 0) {
            listenersByDestination.delete(destination);
            brokerSubscriptions.get(destination)?.unsubscribe();
            brokerSubscriptions.delete(destination);
            lastMessageByDestination.delete(destination);
        }
        // 화면 전환으로 구독자가 0명이 되어도 연결 자체는 유지한다(로그인 세션 동안 계속 유지 —
        // 이전엔 여기서 연결을 끊어서 화면을 오갈 때마다 재연결이 반복됐다). 연결 종료는
        // 로그아웃(auth-session-change)에서만 일어난다.
    };
}

/** 서버로 STOMP 프레임을 보낸다(예: 챗봇 질문 전송 `/app/chat`). 연결이 아직 안 됐으면 연결 후 자동으로 보낸다. */
export function publish(destination: string, body: unknown): void {
    const activeClient = ensureClient();
    if (activeClient?.connected) {
        activeClient.publish({ destination, body: JSON.stringify(body) });
    } else {
        pendingPublishes.push({ destination, body });
    }
}

if (typeof window !== "undefined") {
    window.addEventListener("auth-session-change", () => {
        if (canConnect()) {
            retryIfPending();
        } else {
            stopClient();
        }
    });

    // 화면을 오래 방치했다 돌아온 시점 — 그사이 죽었던 연결을 다시 살려볼 기회를 준다.
    document.addEventListener("visibilitychange", () => {
        if (document.visibilityState === "visible") {
            consecutiveErrors = 0;
            retryIfPending();
        }
    });
}
