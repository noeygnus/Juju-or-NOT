import { getAuthSession, saveAuthSession, type AuthProvider, type AuthSession } from "./authStorage";

interface ApiEnvelope<T> {
    statusCode: number;
    message: string;
    data: T;
}

interface LoginResult {
    isNewUser: boolean;
    onboardingRequired: boolean;
    accessToken: string;
    expiresIn: number;
}

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? "").replace(/\/$/, "");

export class ApiError extends Error {
    constructor(message: string, public readonly status: number) {
        super(message);
        this.name = "ApiError";
    }
}

async function parseResponse<T>(response: Response): Promise<ApiEnvelope<T>> {
    const body = await response.json().catch(() => null) as ApiEnvelope<T> | null;
    if (!response.ok) {
        throw new ApiError(body?.message || "요청을 처리하지 못했습니다.", response.status);
    }
    if (!body?.data) throw new ApiError("서버 응답 형식이 올바르지 않습니다.", response.status);
    return body;
}

export async function exchangeOAuthCode(provider: AuthProvider, code: string) {
    const response = await fetch(`${API_BASE_URL}/api/v1/auth/oauth2/${provider}`, {
        method: "POST",
        credentials: "include",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ code }),
    });
    const { data } = await parseResponse<LoginResult>(response);
    const session: AuthSession = {
        accessToken: data.accessToken,
        expiresAt: Date.now() + data.expiresIn * 1000,
        provider,
        onboardingRequired: data.onboardingRequired || data.isNewUser,
    };
    saveAuthSession(session);
    return { ...data, session };
}

export async function refreshAccessToken() {
    const current = getAuthSession();
    if (!current) return current;

    const response = await fetch(`${API_BASE_URL}/api/v1/auth/token/refresh`, {
        method: "POST",
        credentials: "include",
    });
    const { data } = await parseResponse<{ accessToken: string; accessTokenExpiresIn: number }>(response);
    const refreshed = {
        ...current,
        accessToken: data.accessToken,
        expiresAt: Date.now() + data.accessTokenExpiresIn * 1000,
    };
    saveAuthSession(refreshed);
    return refreshed;
}

/** 서버의 refresh-token 세션을 종료한 뒤 로컬 access token도 제거한다. */
export async function logout() {
    const current = getAuthSession();
    if (!current) return;

    const response = await fetch(`${API_BASE_URL}/api/v1/auth/logout`, {
        method: "POST",
        credentials: "include",
    });
    await parseResponse<void>(response);
}

export async function withdrawAccount() {
    const session = getAuthSession();
    if (!session) throw new ApiError("로그인 정보가 없습니다.", 401);
    const response = await fetch(`${API_BASE_URL}/api/v1/users/me`, {
        method: "DELETE",
        credentials: "include",
        headers: {
            Authorization: `Bearer ${session.accessToken}`,
        },
    });
    const { data } = await parseResponse<{ status: "WITHDRAWN" }>(response);
    return data;
}

export async function checkNicknameAvailability(nickname: string) {
    const query = new URLSearchParams({ nickname });
    const response = await fetch(`${API_BASE_URL}/api/v1/users/nickname-availability?${query}`, {
        method: "GET",
        headers: { Accept: "application/json" },
    });
    const { data } = await parseResponse<{ nickname: string; available: boolean }>(response);
    return data;
}

export async function completeInitialProfile(nickname: string, characterId: number) {
    const session = getAuthSession();
    if (!session) throw new ApiError("로그인 정보가 없습니다.", 401);

    const response = await fetch(`${API_BASE_URL}/api/v1/users/me/profile`, {
        method: "PATCH",
        credentials: "include",
        headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${session.accessToken}`,
        },
        body: JSON.stringify({ nickname, characterId }),
    });
    await parseResponse<{ status: "ACTIVE" }>(response);
    saveAuthSession({ ...session, onboardingRequired: false });
}
