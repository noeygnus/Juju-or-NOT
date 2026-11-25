import { useEffect, useRef, useState } from "react";
import { Link, useLocation, useNavigate } from "react-router";
import { useFixedCanvasStretch } from "../../shared/layout/useFixedCanvasScale";
import { ProfileMenu } from "../../shared/ui/ProfileMenu";
import { getAssetSummary } from "../assets/api/portfolio";
import { getProfileAvatarId, useCurrentProfile } from "../profile/hooks/useCurrentProfile";
import "./HomePage.css";

const W = 1645;
const H = 956;
const START = { x: 822, y: 835 };
const MIN_PLAYER_Y = 710;
const PORTAL_ENTRY_Y = 725;
const TUTORIAL_SLIDES = [
    {
        eyebrow: "STEP 01",
        title: "오늘의 게임을 골라요",
        description: "경제와 오락 중 원하는 카테고리를 선택해 바로 시작할 수 있어요.",
        cards: [["경제", "금융 퀴즈 · 보상 x1.5"], ["오락", "가볍게 즐기는 상식 퀴즈"]],
    },
    {
        eyebrow: "STEP 02",
        title: "답안 박스까지 달려가요",
        description: "방향키 또는 WASD로 움직여 선택한 답안 박스 안에 들어가면 답이 제출돼요.",
        cards: [["이동", "방향키 또는 WASD"], ["선택", "답안 박스 안으로 이동"]],
    },
    {
        eyebrow: "STEP 03",
        title: "모의투자로 순위에 도전해요",
        description: "게임에서 얻은 포인트로 투자하고, 수익률 랭킹에서 다른 플레이어와 경쟁해요.",
        cards: [["모의투자", "포인트로 주식을 사고팔기"], ["랭킹", "수익률로 펼치는 순위 전쟁"]],
    },
] as const;

const TUTORIAL_IMAGES = [
    "/assets/backgrounds/info1(2).png",
    "/assets/backgrounds/info2(2).png",
    "/assets/backgrounds/info3(2).png",
] as const;

const CHARACTER_SPRITES: Record<string, string> = {
    h: "/assets/home/sprite_hwang.png",
    l: "/assets/home/sprite_yong.png",
    t: "/assets/home/sprite_trump.png",
};

const KEYS: Record<string, [number, number]> = {
    ArrowUp: [0, -1],
    KeyW: [0, -1],
    ArrowDown: [0, 1],
    KeyS: [0, 1],
    ArrowLeft: [-1, 0],
    KeyA: [-1, 0],
    ArrowRight: [1, 0],
    KeyD: [1, 0],
};

export function HomePage() {
    const location = useLocation();
    const navigate = useNavigate();

    const [theme, setTheme] = useState<"light" | "dark">(() =>
        localStorage.getItem("homeTheme") === "dark" ? "dark" : "light",
    );
    const [balance, setBalance] = useState("—P");
    const [tutorialStep, setTutorialStep] = useState(0);
    const [isTutorialOpen, setIsTutorialOpen] = useState(false);
    const playerRef = useRef<HTMLDivElement>(null);
    const tutorialOpenRef = useRef(isTutorialOpen);
    const tutorialTouchStartRef = useRef<number | null>(null);
    const playerPositionRef = useRef({ ...START });
    const playerWalkingRef = useRef(false);
    const pageScale = useFixedCanvasStretch(W, H);
    const profile = useCurrentProfile();
    const avatarId = getProfileAvatarId(profile?.characterId);
    const characterSprite = avatarId ? CHARACTER_SPRITES[avatarId] : undefined;

    useEffect(() => {
        let cancelled = false;

        getAssetSummary()
            .then((summary) => {
                if (!cancelled) setBalance(`${summary.availableCash.toLocaleString()}P`);
            })
            .catch(() => {
                if (!cancelled) setBalance("—P");
            });

        return () => {
            cancelled = true;
        };
    }, []);

    useEffect(() => {
        const playerElement = playerRef.current;
        if (!playerElement) return;

        const pressedKeys = new Set<string>();
        let animationFrame = 0;
        let previousTime = performance.now();
        let enteredPortal = false;

        const updateWalkingClass = (moving: boolean) => {
            if (playerWalkingRef.current === moving) return;
            playerWalkingRef.current = moving;
            playerElement.classList.toggle("is-walking", moving);
        };

        const handleKeyDown = (event: KeyboardEvent) => {
            if (event.key === "Escape" && tutorialOpenRef.current) {
                tutorialOpenRef.current = false;
                setIsTutorialOpen(false);
                event.preventDefault();
                return;
            }

            if (!KEYS[event.code]) return;

            if (tutorialOpenRef.current) {
                event.preventDefault();
                return;
            }

            pressedKeys.add(event.code);
            event.preventDefault();
        };

        const handleKeyUp = (event: KeyboardEvent) => {
            pressedKeys.delete(event.code);
        };

        const handleBlur = () => {
            pressedKeys.clear();
            updateWalkingClass(false);
        };

        const update = (time: number) => {
            const elapsed = Math.min(time - previousTime, 32) / 1000;
            previousTime = time;

            let x = 0;
            let y = 0;

            pressedKeys.forEach((key) => {
                x += KEYS[key][0];
                y += KEYS[key][1];
            });

            const moving = Boolean(x || y);
            updateWalkingClass(moving);

            if (moving && !enteredPortal) {
                const unit = Math.hypot(x, y);

                const current = playerPositionRef.current;
                const next = {
                    x: Math.max(250, Math.min(1400, current.x + (x / unit) * 380 * elapsed)),
                    y: Math.max(MIN_PLAYER_Y, Math.min(925, current.y + (y / unit) * 380 * elapsed)),
                };
                playerPositionRef.current = next;
                playerElement.style.transform =
                    `translate3d(-50%, -100%, 0) translate3d(${next.x}px, ${next.y}px, 0)`;

                const enteredGamePortal = next.y <= PORTAL_ENTRY_Y && next.x >= 315 && next.x <= 805;
                const enteredStockPortal = next.y <= PORTAL_ENTRY_Y && next.x >= 890 && next.x <= 1380;

                if (enteredGamePortal || enteredStockPortal) {
                    enteredPortal = true;
                    navigate(enteredGamePortal ? "/game" : "/stock");
                }
            }

            animationFrame = requestAnimationFrame(update);
        };

        window.addEventListener("keydown", handleKeyDown);
        window.addEventListener("keyup", handleKeyUp);
        window.addEventListener("blur", handleBlur);

        animationFrame = requestAnimationFrame(update);

        return () => {
            cancelAnimationFrame(animationFrame);
            window.removeEventListener("keydown", handleKeyDown);
            window.removeEventListener("keyup", handleKeyUp);
            window.removeEventListener("blur", handleBlur);
        };
    }, [navigate]);

    const toggleTheme = () => {
        setTheme((current) => {
            const next = current === "light" ? "dark" : "light";
            localStorage.setItem("homeTheme", next);
            return next;
        });
    };

    const closeTutorial = () => {
        tutorialOpenRef.current = false;
        setIsTutorialOpen(false);
    };

    const openTutorial = () => {
        tutorialOpenRef.current = true;
        setTutorialStep(0);
        setIsTutorialOpen(true);
    };

    const goToTutorialStep = (nextStep: number) => {
        setTutorialStep(Math.max(0, Math.min(TUTORIAL_SLIDES.length - 1, nextStep)));
    };

    const handleTutorialPointerUp = (event: React.PointerEvent<HTMLElement>) => {
        const startX = tutorialTouchStartRef.current;
        tutorialTouchStartRef.current = null;
        if (startX === null) return;

        const distance = event.clientX - startX;
        if (Math.abs(distance) < 48) return;
        goToTutorialStep(tutorialStep + (distance < 0 ? 1 : -1));
    };

    const tutorial = TUTORIAL_SLIDES[tutorialStep];
    const tutorialImage = TUTORIAL_IMAGES[tutorialStep];

    return (
        <main
            className={`home-page${
                location.state?.authFadeIn ? " home-page--auth-entry" : ""
            }`}
        >
            <div
                className="home-stage"
                style={{
                    transform: `translate(-50%, 0) scale(${pageScale.x}, ${pageScale.y})`,
                }}
            >
                <img
                    className="home-background"
                    src={
                        theme === "light"
                            ? "/assets/home/main_light-lobby.png"
                            : "/assets/home/main_dark-lobby.png"
                    }
                    alt=""
                />

                <div className="home-overlay">
                    <img
                        className="home-logo"
                        src={`/assets/home/logo_${theme}.png`}
                        alt="주주 될래말래"
                    />

                    <Link
                        className="home-route-link home-route-link--game"
                        to="/game"
                    >
                        <span className="sr-only">게임하러 가기</span>
                    </Link>

                    <Link
                        className="home-route-link home-route-link--stock"
                        to="/stock"
                    >
                        <span className="sr-only">주식하러 가기</span>
                    </Link>

                    <div
                        ref={playerRef}
                        className="home-player"
                        style={{
                            transform: `translate3d(-50%, -100%, 0) translate3d(${START.x}px, ${START.y}px, 0)`,
                        }}
                        aria-hidden="true"
                    >
                        {characterSprite && (
                            <>
                                <i
                                    className="home-player__character is-profile-character"
                                    style={{ backgroundImage: `url("${characterSprite}")` }}
                                />
                                <i className="home-player__dog" />
                            </>
                        )}
                    </div>

                    <button
                        className={`home-theme-toggle home-theme-toggle--${theme}`}
                        type="button"
                        aria-label={
                            theme === "light"
                                ? "다크 모드로 전환"
                                : "라이트 모드로 전환"
                        }
                        onClick={toggleTheme}
                    >
                        <img
                            src={
                                theme === "light"
                                    ? "/assets/home/moon.png"
                                    : "/assets/home/sun.png"
                            }
                            alt=""
                        />
                    </button>

                    <button className="home-guide-toggle" type="button" onClick={openTutorial}>
                        이용 방법
                    </button>

                    {isTutorialOpen && (
                        <section
                            className="home-tutorial"
                            role="dialog"
                            aria-modal="true"
                            aria-label={`이용 방법 ${tutorialStep + 1} / ${TUTORIAL_SLIDES.length}`}
                            onPointerDown={(event) => { tutorialTouchStartRef.current = event.clientX; }}
                            onPointerUp={handleTutorialPointerUp}
                        >
                            <div className={`home-tutorial__card home-tutorial__card--${tutorialStep}`}>
                                <img className="home-tutorial__image" src={tutorialImage} alt={`이용 방법 ${tutorialStep + 1}단계`} />
                                <button
                                    className="home-tutorial__close-hitbox"
                                    type="button"
                                    aria-label="이용 방법 닫기"
                                    onPointerDown={(event) => event.stopPropagation()}
                                    onClick={closeTutorial}
                                />
                                {tutorialStep > 0 && (
                                    <button
                                        className="home-tutorial__previous-hitbox"
                                        type="button"
                                        aria-label="이전 안내"
                                        onPointerDown={(event) => event.stopPropagation()}
                                        onClick={() => goToTutorialStep(tutorialStep - 1)}
                                    />
                                )}
                                <button
                                    className="home-tutorial__next-hitbox"
                                    type="button"
                                    aria-label={tutorialStep === TUTORIAL_SLIDES.length - 1 ? "이용 시작하기" : "다음 안내"}
                                    onPointerDown={(event) => event.stopPropagation()}
                                    onClick={() => tutorialStep === TUTORIAL_SLIDES.length - 1
                                        ? closeTutorial()
                                        : goToTutorialStep(tutorialStep + 1)}
                                />
                                <p className="home-tutorial__eyebrow">{tutorial.eyebrow}</p>
                                <h1>{tutorial.title}</h1>
                                <p className="home-tutorial__description">{tutorial.description}</p>
                                <div className="home-tutorial__items">
                                    {tutorial.cards.map(([title, text]) => (
                                        <article key={title}>
                                            <strong>{title}</strong>
                                            <span>{text}</span>
                                        </article>
                                    ))}
                                </div>
                                <p className="home-tutorial__swipe">좌우로 밀어서 다음 안내 보기</p>
                                <div className="home-tutorial__footer">
                                    <button type="button" onClick={() => goToTutorialStep(tutorialStep - 1)} disabled={tutorialStep === 0}>이전</button>
                                    <div className="home-tutorial__dots" aria-label={`${tutorialStep + 1}번째 안내`}>
                                        {TUTORIAL_SLIDES.map((_, index) => <i key={index} className={index === tutorialStep ? "is-active" : ""} />)}
                                    </div>
                                    {tutorialStep === TUTORIAL_SLIDES.length - 1 ? (
                                        <button type="button" className="home-tutorial__start" onClick={closeTutorial}>시작하기</button>
                                    ) : (
                                        <button type="button" className="home-tutorial__next" onClick={() => goToTutorialStep(tutorialStep + 1)}>다음</button>
                                    )}
                                </div>
                            </div>
                            <button className="home-tutorial__skip" type="button" onClick={closeTutorial}>건너뛰기</button>
                        </section>
                    )}
                </div>
            </div>
            {!isTutorialOpen && (
                <div className="home-profile">
                    <ProfileMenu balance={balance} />
                </div>
            )}
        </main>
    );
}
