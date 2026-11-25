export type AuthProvider = "google" | "ssafy";

export interface AuthSession {
    accessToken: string;
    expiresAt: number;
    provider: AuthProvider;
    onboardingRequired: boolean;
}

const AUTH_STORAGE_KEY = "joojooAuth";

export function getAuthSession(): AuthSession | null {
    try {
        const rawSession = localStorage.getItem(AUTH_STORAGE_KEY);
        if (!rawSession) return null;
        const session = JSON.parse(rawSession) as AuthSession;
        if (session.provider !== "google" && session.provider !== "ssafy") {
            localStorage.removeItem(AUTH_STORAGE_KEY);
            return null;
        }
        return session;
    } catch {
        localStorage.removeItem(AUTH_STORAGE_KEY);
        return null;
    }
}

export function saveAuthSession(session: AuthSession) {
    localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(session));
    window.dispatchEvent(new Event("auth-session-change"));
}

export function clearAuthSession() {
    localStorage.removeItem(AUTH_STORAGE_KEY);
    window.dispatchEvent(new Event("auth-session-change"));
}

export function isSessionUsable(session: AuthSession | null) {
    return Boolean(
        session?.accessToken
        && Number.isFinite(session.expiresAt)
        && session.expiresAt > Date.now(),
    );
}
