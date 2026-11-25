import type { AuthProvider } from "./authStorage";

const OAUTH_STATE_KEY = "joojooOAuthState";
const OAUTH_PROVIDER_KEY = "joojooOAuthProvider";

interface ProviderConfig {
    authorizationUrl: string;
    clientId: string;
    redirectUri: string;
    scope: string;
}

function getProviderConfig(provider: AuthProvider): ProviderConfig {
    const origin = window.location.origin;
    if (provider === "google") {
        return {
            authorizationUrl: import.meta.env.VITE_GOOGLE_AUTHORIZATION_URL || "https://accounts.google.com/o/oauth2/v2/auth",
            clientId: import.meta.env.VITE_GOOGLE_CLIENT_ID || "",
            redirectUri: import.meta.env.VITE_GOOGLE_REDIRECT_URI || `${origin}/auth/callback/google`,
            scope: "openid email profile",
        };
    }
    return {
        authorizationUrl: import.meta.env.VITE_SSAFY_AUTHORIZATION_URL || "",
        clientId: import.meta.env.VITE_SSAFY_CLIENT_ID || "",
        redirectUri: import.meta.env.VITE_SSAFY_REDIRECT_URI || `${origin}/auth/callback/ssafy`,
        scope: import.meta.env.VITE_SSAFY_SCOPE || "openid email profile",
    };
}

export function beginOAuthLogin(provider: AuthProvider) {
    const config = getProviderConfig(provider);
    if (!config.authorizationUrl || !config.clientId) {
        const label = provider === "google" ? "Google" : "SSAFY";
        throw new Error(`${label} OAuth 환경변수 설정이 필요합니다.`);
    }

    const stateBytes = crypto.getRandomValues(new Uint8Array(24));
    const state = Array.from(stateBytes, (byte) => byte.toString(16).padStart(2, "0")).join("");
    sessionStorage.setItem(OAUTH_STATE_KEY, state);
    sessionStorage.setItem(OAUTH_PROVIDER_KEY, provider);

    const url = new URL(config.authorizationUrl);
    url.searchParams.set("client_id", config.clientId);
    url.searchParams.set("redirect_uri", config.redirectUri);
    url.searchParams.set("response_type", "code");
    url.searchParams.set("scope", config.scope);
    url.searchParams.set("state", state);
    window.location.assign(url.toString());
}

export function validateOAuthCallback(provider: AuthProvider, returnedState: string | null) {
    const expectedState = sessionStorage.getItem(OAUTH_STATE_KEY);
    const expectedProvider = sessionStorage.getItem(OAUTH_PROVIDER_KEY);
    sessionStorage.removeItem(OAUTH_STATE_KEY);
    sessionStorage.removeItem(OAUTH_PROVIDER_KEY);
    return Boolean(returnedState && expectedState === returnedState && expectedProvider === provider);
}
