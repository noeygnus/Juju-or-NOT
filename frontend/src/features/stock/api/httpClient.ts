import { getAuthSession } from "../../auth/authStorage";
import { refreshAccessToken } from "../../auth/authApi";

interface ApiEnvelope<T> {
    statusCode: number;
    message: string;
    data: T;
}

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? "").replace(/\/$/, "");

export class ApiError extends Error {
    constructor(message: string, public readonly status: number) {
        super(message);
        this.name = "ApiError";
    }
}

type QueryValue = string | number | undefined;

interface RequestOptions {
    method?: "GET" | "POST" | "PATCH" | "DELETE";
    query?: Record<string, QueryValue>;
    body?: unknown;
}

function buildQueryString(query?: Record<string, QueryValue>): string {
    if (!query) return "";
    const params = new URLSearchParams();
    for (const [key, value] of Object.entries(query)) {
        if (value !== undefined) params.set(key, String(value));
    }
    const serialized = params.toString();
    return serialized ? `?${serialized}` : "";
}

async function parseBody<T>(response: Response): Promise<T | null> {
    const text = await response.text();
    if (!text) return null;
    return JSON.parse(text) as T;
}

/** 401 응답을 한 번만 `refreshAccessToken()`으로 재시도한다. 그 외 실패는 `ApiError`로 던진다. */
async function request<T>(path: string, options: RequestOptions = {}, allowRetry = true): Promise<T> {
    const session = getAuthSession();

    const response = await fetch(`${API_BASE_URL}${path}${buildQueryString(options.query)}`, {
        method: options.method ?? "GET",
        credentials: "include",
        headers: {
            "Content-Type": "application/json",
            ...(session ? { Authorization: `Bearer ${session.accessToken}` } : {}),
        },
        body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    });

    if (response.status === 401 && allowRetry && session) {
        await refreshAccessToken();
        return request<T>(path, options, false);
    }

    const envelope = await parseBody<ApiEnvelope<T>>(response);
    if (!response.ok) {
        throw new ApiError(envelope?.message || "요청을 처리하지 못했습니다.", response.status);
    }
    return envelope?.data as T;
}

export function apiGet<T>(path: string, query?: Record<string, QueryValue>): Promise<T> {
    return request<T>(path, { method: "GET", query });
}

export function apiPost<T>(path: string, body?: unknown): Promise<T> {
    return request<T>(path, { method: "POST", body });
}

export function apiPatch<T>(path: string, body?: unknown): Promise<T> {
    return request<T>(path, { method: "PATCH", body });
}

export function apiDelete<T = void>(path: string): Promise<T> {
    return request<T>(path, { method: "DELETE" });
}
