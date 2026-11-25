import { useMemo, useState } from "react";
import { useNavigate } from "react-router";
import { useFixedCanvasStretch } from "../../shared/layout/useFixedCanvasScale";
import { updateCurrentProfileIdentity } from "../profile/hooks/useCurrentProfile";
import { ApiError, checkNicknameAvailability, completeInitialProfile, logout } from "./authApi";
import { clearAuthSession } from "./authStorage";
import "./ProfileSetupPage.css";

const DESIGN_WIDTH = 1672;
const DESIGN_HEIGHT = 941;

const characters = [
    {
        id: 1,
        name: "자용님",
        description: "지갑이 갤럭시급인 자용님",
        silhouette: "/assets/profile/silhouette_yong.png",
        selectedImage: "/assets/profile/select_yong.png",
        walkingImage: "/assets/home/sprite_yong.png",
        avatar: "l",
    },
    {
        id: 0,
        name: "황사장",
        description: "가죽잠바 입은 황사장",
        silhouette: "/assets/profile/silhouette_hwang.png",
        selectedImage: "/assets/profile/select_hwang.png",
        walkingImage: "/assets/home/sprite_hwang.png",
        avatar: "h",
    },
    {
        id: 2,
        name: "트럼프",
        description: "빨간 넥타이가 잘 어울리는 럼프씨",
        silhouette: "/assets/profile/silhouette_trump.png",
        selectedImage: "/assets/profile/select_trump.png",
        walkingImage: "/assets/home/sprite_trump.png",
        avatar: "t",
    },
] as const;

type SetupStep = "character" | "nickname";
type NicknameStatus = "idle" | "checking" | "available" | "unavailable";

export function ProfileSetupPage() {
    const navigate = useNavigate();
    const pageScale = useFixedCanvasStretch(DESIGN_WIDTH, DESIGN_HEIGHT);
    const [step, setStep] = useState<SetupStep>("character");
    const [selectedId, setSelectedId] = useState<number | null>(null);
    const [nickname, setNickname] = useState("");
    const [checkedNickname, setCheckedNickname] = useState("");
    const [nicknameStatus, setNicknameStatus] = useState<NicknameStatus>("idle");
    const [message, setMessage] = useState("");
    const [isSubmitting, setIsSubmitting] = useState(false);

    const selectedCharacter = useMemo(
        () => characters.find((character) => character.id === selectedId) ?? null,
        [selectedId],
    );

    const selectCharacter = (characterId: number) => {
        setSelectedId(characterId);
        setStep("nickname");
        setMessage("");
    };

    const returnToCharacters = () => {
        if (isSubmitting) return;
        setStep("character");
        setMessage("");
    };

    const returnToLogin = async () => {
        try {
            await logout();
        } finally {
            clearAuthSession();
            navigate("/login", { replace: true });
        }
    };

    const checkNickname = async () => {
        const value = nickname.trim();
        if (!value) {
            setNicknameStatus("idle");
            setMessage("닉네임을 입력해주세요.");
            return false;
        }

        setNicknameStatus("checking");
        setMessage("닉네임을 확인하고 있습니다.");
        try {
            const result = await checkNicknameAvailability(value);
            setCheckedNickname(value);
            setNicknameStatus(result.available ? "available" : "unavailable");
            setMessage(result.available ? "사용 가능한 닉네임입니다." : "이미 사용 중인 닉네임입니다.");
            return result.available;
        } catch (error) {
            setNicknameStatus("idle");
            setMessage(error instanceof Error ? error.message : "닉네임을 확인하지 못했습니다.");
            return false;
        }
    };

    const submitProfile = async () => {
        const value = nickname.trim();
        if (!selectedCharacter) {
            setStep("character");
            return;
        }
        if (!value) {
            setMessage("닉네임을 입력해주세요.");
            return;
        }
        if (nicknameStatus !== "available" || checkedNickname !== value) {
            setMessage("닉네임 중복 확인을 먼저 해주세요.");
            return;
        }

        setIsSubmitting(true);
        setMessage("");
        try {
            await completeInitialProfile(value, selectedCharacter.id);
            updateCurrentProfileIdentity(value, selectedCharacter.id);
            const walkingImage = new Image();
            walkingImage.src = selectedCharacter.walkingImage;
            void walkingImage.decode().catch(() => undefined);
            navigate("/main", { replace: true, state: { authFadeIn: true } });
        } catch (error) {
            setIsSubmitting(false);
            if (error instanceof ApiError && error.status === 409) {
                setNicknameStatus("unavailable");
                setMessage("이미 사용 중인 닉네임입니다.");
            } else {
                setMessage(error instanceof Error ? error.message : "프로필을 저장하지 못했습니다.");
            }
        }
    };

    return (
        <main className="profile-setup-page">
            <div
                className={`profile-setup-stage profile-setup-stage--${step}`}
                style={{ transform: `translateX(-50%) scale(${pageScale.x}, ${pageScale.y})` }}
            >
                <img className="profile-setup-background" src="/assets/backgrounds/select.png" alt="" />

                {step === "character" && (
                    <button
                        className="profile-setup-login-back"
                        type="button"
                        onClick={() => void returnToLogin()}
                        aria-label="로그인 화면으로 돌아가기"
                    >
                        <span aria-hidden="true">⟵</span>
                    </button>
                )}

                {step === "character" ? (
                    <section className="character-select" aria-label="캐릭터 선택">
                        {characters.map((character) => (
                            <button
                                key={character.id}
                                className="character-select__card"
                                type="button"
                                onClick={() => selectCharacter(character.id)}
                                aria-label={`${character.name} 선택`}
                            >
                                <span className="character-select__portrait" aria-hidden="true">
                                    <img
                                        className="character-select__portrait-silhouette"
                                        src={character.silhouette}
                                        alt=""
                                    />
                                    <img
                                        className="character-select__portrait-reveal"
                                        src={character.selectedImage}
                                        alt=""
                                    />
                                </span>
                                <strong>{character.description}</strong>
                            </button>
                        ))}
                    </section>
                ) : selectedCharacter ? (
                    <section className="passenger-setup" aria-label="닉네임 설정">
                        <button
                            className="passenger-setup__back"
                            type="button"
                            onClick={returnToCharacters}
                            disabled={isSubmitting}
                            aria-label="캐릭터 선택 화면으로 돌아가기"
                        >
                            <span aria-hidden="true">⟵</span>
                        </button>

                        <button className="passenger-setup__character" type="button" onClick={returnToCharacters}>
                            <img src={selectedCharacter.selectedImage} alt={selectedCharacter.name} />
                            <span>캐릭터 다시 선택</span>
                        </button>

                        <div className="passenger-setup__form">
                            <p className="passenger-setup__eyebrow">PASSENGER NAME</p>
                            <h1>닉네임을 입력해주세요</h1>

                            <div className="passenger-setup__input-row">
                                <div className="passenger-setup__input-wrap">
                                    <input
                                        value={nickname}
                                        maxLength={20}
                                        onChange={(event) => {
                                            setNickname(event.target.value);
                                            setCheckedNickname("");
                                            setNicknameStatus("idle");
                                            setMessage("");
                                        }}
                                        onKeyDown={(event) => {
                                            if (event.key === "Enter") void checkNickname();
                                        }}
                                        aria-label="닉네임"
                                        placeholder="닉네임"
                                        autoFocus
                                    />
                                    <span>{nickname.length}/20</span>
                                </div>
                                <button
                                    className="passenger-setup__check"
                                    type="button"
                                    onClick={() => void checkNickname()}
                                    disabled={nicknameStatus === "checking" || isSubmitting}
                                >
                                    {nicknameStatus === "checking" ? "확인 중" : "중복 확인"}
                                </button>
                            </div>

                            {message && (
                                <p
                                    className={`passenger-setup__message passenger-setup__message--${nicknameStatus}`}
                                    role="status"
                                >
                                    {nicknameStatus === "available" && <span aria-hidden="true">✓</span>}
                                    {message}
                                </p>
                            )}

                            <button
                                className="passenger-setup__submit"
                                type="button"
                                onClick={() => void submitProfile()}
                                disabled={isSubmitting}
                            >
                                {isSubmitting ? "등록 중..." : "선택 완료"}
                            </button>
                        </div>
                    </section>
                ) : null}
            </div>

        </main>
    );
}
