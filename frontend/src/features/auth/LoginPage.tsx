import { useEffect, useState } from "react";
import { useLocation, useNavigate } from "react-router";
import { useFixedCanvasScale } from "../../shared/layout/useFixedCanvasScale";
import { ApiError, refreshAccessToken } from "./authApi";
import {
    clearAuthSession,
    getAuthSession,
    isSessionUsable,
    type AuthSession,
} from "./authStorage";
import { beginOAuthLogin } from "./oauth";
import "./LoginPage.css";

const LOGIN_DESIGN_WIDTH = 1672;
const LOGIN_DESIGN_HEIGHT = 941;

const providers = [
    { id: "ssafy", label: "SSAFY", icon: "/assets/auth/ssafy.png" },
    { id: "google", label: "Google", icon: "/assets/auth/google.png" },
] as const;

const benefits = [
    { title: "게임으로 배우고", description: "퀴즈로 금융 개념 익히기", image: "/assets/auth/game.png" },
    { title: "투자로 성장하고", description: "모의투자로 투자 경험하기", image: "/assets/auth/stock.png" },
    { title: "랭킹으로 경쟁하자", description: "성과를 비교하며 도전하기", image: "/assets/auth/rank.png" },
];

export function LoginPage() {
    const navigate = useNavigate();
    const location = useLocation();
    const loginState = location.state as { completeLogin?: boolean; onboardingRequired?: boolean } | null;
    const shouldCompleteLogin = Boolean(loginState?.completeLogin);
    const onboardingRequired = loginState?.onboardingRequired ?? getAuthSession()?.onboardingRequired ?? false;
    const [isReady, setIsReady] = useState(shouldCompleteLogin);
    const [errorMessage, setErrorMessage] = useState("");
    const [isRestoringSession, setIsRestoringSession] = useState(
        () => !shouldCompleteLogin && Boolean(getAuthSession()),
    );
    const pageScale = useFixedCanvasScale(LOGIN_DESIGN_WIDTH, LOGIN_DESIGN_HEIGHT);

    useEffect(() => {
        const introTimer = window.setTimeout(() => setIsReady(true), 800);
        const preventKeyboardZoom = (event: KeyboardEvent) => {
            if ((event.ctrlKey || event.metaKey) && ["+", "-", "=", "0"].includes(event.key)) event.preventDefault();
        };
        window.addEventListener("keydown", preventKeyboardZoom);
        return () => {
            window.clearTimeout(introTimer);
            window.removeEventListener("keydown", preventKeyboardZoom);
        };
    }, []);

    useEffect(() => {
        if (!shouldCompleteLogin) return;
        const timer = window.setTimeout(() => {
            navigate(onboardingRequired ? "/signup/profile" : "/main", {
                replace: true,
                state: onboardingRequired ? undefined : { authFadeIn: true },
            });
        }, 380);
        return () => window.clearTimeout(timer);
    }, [navigate, onboardingRequired, shouldCompleteLogin]);

    useEffect(() => {
        if (shouldCompleteLogin) return;

        const storedSession = getAuthSession();
        if (!storedSession) {
            const timer = window.setTimeout(() => setIsRestoringSession(false), 0);
            return () => window.clearTimeout(timer);
        }
        let cancelled = false;

        const continueWithSession = (session: AuthSession) => {
            if (cancelled) return;
            navigate(session.onboardingRequired ? "/signup/profile" : "/main", { replace: true });
        };

        if (isSessionUsable(storedSession)) {
            continueWithSession(storedSession);
        } else {
            refreshAccessToken()
                .then((session) => {
                    if (session) continueWithSession(session);
                    else if (!cancelled) setIsRestoringSession(false);
                })
                .catch((error: unknown) => {
                    if (error instanceof ApiError && [400, 401, 404].includes(error.status)) {
                        clearAuthSession();
                    } else if (!cancelled) {
                        setErrorMessage("로그인 상태를 확인하지 못했습니다. 잠시 후 다시 접속해주세요.");
                    }
                    if (!cancelled) setIsRestoringSession(false);
                });
        }

        return () => {
            cancelled = true;
        };
    }, [navigate, shouldCompleteLogin]);

    useEffect(() => {
        const theme = localStorage.getItem("homeTheme") === "dark" ? "dark" : "light";
        [theme === "light" ? "main_light-lobby" : "main_dark-lobby", `logo_${theme}`].forEach((name) => {
            const image = new Image();
            image.src = `/assets/home/${name}.png`;
            void image.decode().catch(() => undefined);
        });
    }, []);

    const handleProviderLogin = (provider: typeof providers[number]["id"]) => {
        setErrorMessage("");
        try {
            beginOAuthLogin(provider);
        } catch (error) {
            setErrorMessage(error instanceof Error ? error.message : "로그인을 시작하지 못했습니다.");
        }
    };

    const isTransitioning = shouldCompleteLogin || isRestoringSession;

    return (
        <main className={`login-page${isReady ? " login-page--ready" : ""}${isTransitioning ? " login-page--transitioning" : ""}`}>
            <div className="login-scene">
                <div className="login-background" />
                <div className="login-layout" style={{ transform: `translate(-50%, 0) scale(${pageScale})` }}>
                    <section className="login-brand" aria-label="주주 될래말래">
                        <img className="login-logo" src="/assets/logo.png" alt="주주 될래말래" />
                    </section>
                    <section className="login-benefits" aria-label="서비스 소개">
                        {benefits.map((benefit) => (
                            <article className="login-benefit" key={benefit.title}>
                                <img src={benefit.image} alt="" />
                                <h2>{benefit.title}</h2>
                                <p>{benefit.description}</p>
                            </article>
                        ))}
                    </section>
                    <section className="login-intro" aria-label="로그인 안내">
                        <p className="login-intro__eyebrow">✈ READY TO INVEST?</p>
                        <h1>투자 여행을 시작해볼까요?</h1>
                        <p className="login-intro__description">게임으로 자산을 모아 모의투자에 도전해보세요!</p>
                    </section>
                    <section className="login-ticket" aria-label="로그인 방법 선택">
                        <div className="login-ticket-content">
                            <div className="login-providers">
                                {providers.map((provider) => (
                                    <button
                                        key={provider.id}
                                        type="button"
                                        className={`login-provider login-provider--${provider.id}`}
                                        onClick={() => handleProviderLogin(provider.id)}
                                        disabled={isTransitioning}
                                    >
                                        <img className="login-provider-icon" src={provider.icon} alt="" />
                                        <span>{provider.label} 계정으로 시작하기</span>
                                    </button>
                                ))}
                            </div>
                        </div>
                    </section>

                </div>
                {errorMessage && <p className="login-error" role="alert">{errorMessage}</p>}
            </div>

        </main>
    );
}
