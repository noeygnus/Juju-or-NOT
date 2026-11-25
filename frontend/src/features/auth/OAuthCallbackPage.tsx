import { useEffect, useRef, useState } from "react";
import { useNavigate, useParams, useSearchParams } from "react-router";
import { exchangeOAuthCode } from "./authApi";
import { validateOAuthCallback } from "./oauth";
import type { AuthProvider } from "./authStorage";
import "./OAuthCallbackPage.css";

export function OAuthCallbackPage() {
    const { provider: providerParam } = useParams();
    const [searchParams] = useSearchParams();
    const navigate = useNavigate();
    const started = useRef(false);
    const [errorMessage, setErrorMessage] = useState("");

    useEffect(() => {
        if (started.current) return;
        started.current = true;

        const provider = providerParam as AuthProvider;
        const code = searchParams.get("code");
        const oauthError = searchParams.get("error");
        const state = searchParams.get("state");

        const processCallback = async () => {
            await Promise.resolve();
            if (!(["google", "ssafy"] as string[]).includes(provider) || oauthError || !code) {
                setErrorMessage("로그인이 취소되었거나 인증 코드를 받지 못했습니다.");
                return;
            }
            if (!validateOAuthCallback(provider, state)) {
                setErrorMessage("로그인 요청을 확인할 수 없습니다. 다시 시도해주세요.");
                return;
            }

            try {
                const { session } = await exchangeOAuthCode(provider, code);
                navigate("/login", {
                    replace: true,
                    state: {
                        completeLogin: true,
                        onboardingRequired: session.onboardingRequired,
                    },
                });
            } catch (error: unknown) {
                setErrorMessage(error instanceof Error ? error.message : "로그인에 실패했습니다.");
            }
        };
        void processCallback();
    }, [navigate, providerParam, searchParams]);

    return (
        <main className="oauth-callback-page">
            {errorMessage ? (
                <section className="oauth-callback-card" role="alert">
                    <strong>로그인에 실패했습니다.</strong>
                    <p>{errorMessage}</p>
                    <button type="button" onClick={() => navigate("/login", { replace: true })}>로그인 화면으로</button>
                </section>
            ) : (
                <p role="status">로그인 정보를 확인하고 있습니다.</p>
            )}
        </main>
    );
}
