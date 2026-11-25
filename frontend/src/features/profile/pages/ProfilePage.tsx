import { useEffect, useState } from "react";
import { useNavigate, useSearchParams } from "react-router";
import { ProfileMenu } from "../../../shared/ui/ProfileMenu";
import { checkNicknameAvailability, withdrawAccount } from "../../auth/authApi";
import { clearAuthSession } from "../../auth/authStorage";
import { getHoldings } from "../../assets/api/holdings";
import { getAssetSummary, type AssetSummary } from "../../assets/api/portfolio";
import { getInvestmentRanking } from "../../ranking/api/investmentRanking";
import { useMarketStatus } from "../../stock/hooks/useMarketStatus";
import { formatClock } from "../../stock/utils/formatTime";
import { updateMyCharacter, updateMyNickname } from "../api/profile";
import { clearCurrentProfile, updateCurrentProfileIdentity, useCurrentProfile } from "../hooks/useCurrentProfile";
import { WrongNoteList } from "../components/WrongNoteList";
import "./ProfilePage.css";

const profileCharacters = [
    { id: 1, name: "지갑이 갤럭시급인 자용님", image: "/assets/mypage/characters/yong.png", silhouette: "/assets/mypage/characters/silhouette_yong.png", avatar: "l" },
    { id: 0, name: "가죽잠바 입은 황사장", image: "/assets/mypage/characters/hwang.png", silhouette: "/assets/mypage/characters/silhouette_hwang.png", avatar: "h" },
    { id: 2, name: "빨간 넥타이가 잘 어울리는 럼프씨", image: "/assets/mypage/characters/trump.png", silhouette: "/assets/mypage/characters/silhouette_trump.png", avatar: "t" },
] as const;

type MypageIconName = "user" | "notes" | "pencil" | "trash" | "mail";

function MypageIcon({ name }: { name: MypageIconName }) {
    return (
        <svg className="mypage__ui-icon" viewBox="0 0 24 24" aria-hidden="true">
            {name === "user" && <><circle cx="12" cy="7" r="4" /><path d="M4 21c0-4.4 3.6-8 8-8s8 3.6 8 8" /></>}
            {name === "notes" && <><rect x="5" y="4" width="14" height="17" rx="1.5" /><path d="M9 2v4M15 2v4M8.5 10h7M8.5 14h7M8.5 18h5" /></>}
            {name === "pencil" && <><path d="m4 16-1 5 5-1L20 8l-4-4L4 16Z" /><path d="m13.5 6.5 4 4" /></>}
            {name === "trash" && <><path d="M4 7h16M9 7V4h6v3M7 7l1 14h8l1-14M10 11v6M14 11v6" /></>}
            {name === "mail" && <><rect x="3" y="5" width="18" height="14" rx="2" /><path d="m4 7 8 6 8-6" /></>}
        </svg>
    );
}

function RankAsOfTime() {
    const { displayNowMs } = useMarketStatus();

    if (displayNowMs === null) return null;

    const currentTime = formatClock(displayNowMs);
    return <time className="mypage__rank-time" dateTime={currentTime}>{currentTime} 기준</time>;
}

function formatStockPnl(summary: AssetSummary | null, hasHoldings: boolean | null) {
    if (!summary || hasHoldings !== true) return "-";
    return `${summary.stockPnl.toLocaleString()}원`;
}

function formatStockReturnRate(summary: AssetSummary | null, hasHoldings: boolean | null) {
    if (!summary || hasHoldings !== true) return "-";
    const sign = summary.stockReturnRate > 0 ? "+ " : "";
    return `${sign}${summary.stockReturnRate.toFixed(2)}%`;
}

function formatJoinedAt(joinedAt: string) {
    const date = new Date(joinedAt);
    if (Number.isNaN(date.getTime())) return "-";
    return [date.getFullYear(), String(date.getMonth() + 1).padStart(2, "0"), String(date.getDate()).padStart(2, "0")].join(".");
}

export function ProfilePage() {
    const [searchParams] = useSearchParams();
    const [activeTab, setActiveTab] = useState<"profile" | "notes">(() => searchParams.get("tab") === "notes" ? "notes" : "profile");
    const [nicknameDraft, setNicknameDraft] = useState("");
    const [isEditingNickname, setIsEditingNickname] = useState(false);
    const [checkedNickname, setCheckedNickname] = useState("");
    const [nicknameCheckMessage, setNicknameCheckMessage] = useState("");
    const [isCheckingNickname, setIsCheckingNickname] = useState(false);
    const [isSavingNickname, setIsSavingNickname] = useState(false);
    const [assetSummary, setAssetSummary] = useState<AssetSummary | null>(null);
    const [rank, setRank] = useState<number | null>(null);
    const [hasHoldings, setHasHoldings] = useState<boolean | null>(null);
    const [isCharacterPickerOpen, setIsCharacterPickerOpen] = useState(false);
    const [isUpdatingCharacter, setIsUpdatingCharacter] = useState(false);
    const [characterUpdateError, setCharacterUpdateError] = useState("");
    const [isWithdrawModalOpen, setIsWithdrawModalOpen] = useState(false);
    const [isWithdrawing, setIsWithdrawing] = useState(false);
    const navigate = useNavigate();
    const currentProfile = useCurrentProfile();
    const nickname = currentProfile?.nickname ?? "";
    const characterId = currentProfile?.characterId ?? null;
    const email = currentProfile?.email || "-";
    const joinedAt = currentProfile ? formatJoinedAt(currentProfile.joinedAt) : "-";

    const selectedCharacter = profileCharacters.find((character) => character.id === characterId);

    useEffect(() => {
        let cancelled = false;

        getAssetSummary()
            .then((summary) => {
                if (!cancelled) setAssetSummary(summary);
            })
            .catch(() => undefined);

        getInvestmentRanking("amount", 0, 1)
            .then((result) => {
                if (!cancelled) setRank(result.myRanking?.rank ?? null);
            })
            .catch(() => undefined);

        getHoldings()
            .then((holdings) => {
                if (!cancelled) setHasHoldings(holdings.length > 0);
            })
            .catch(() => undefined);

        return () => {
            cancelled = true;
        };
    }, []);

    const checkNickname = async () => {
        const nextNickname = nicknameDraft.trim();
        if (!nextNickname) {
            setNicknameCheckMessage("닉네임을 입력해주세요.");
            return;
        }
        if (nextNickname === nickname) {
            setCheckedNickname(nextNickname);
            setNicknameCheckMessage("현재 사용 중인 닉네임입니다.");
            return;
        }

        setIsCheckingNickname(true);
        setNicknameCheckMessage("");
        try {
            const result = await checkNicknameAvailability(nextNickname);
            setCheckedNickname(result.available ? nextNickname : "");
            setNicknameCheckMessage(result.available ? "사용 가능한 닉네임입니다." : "이미 사용 중인 닉네임입니다.");
        } catch (error) {
            setCheckedNickname("");
            setNicknameCheckMessage(error instanceof Error ? error.message : "닉네임을 확인하지 못했습니다.");
        } finally {
            setIsCheckingNickname(false);
        }
    };

    const saveNickname = async () => {
        const nextNickname = nicknameDraft.trim();
        if (!nextNickname || checkedNickname !== nextNickname || isSavingNickname) {
            setNicknameCheckMessage("닉네임 중복 확인을 먼저 해주세요.");
            return;
        }

        setIsSavingNickname(true);
        try {
            const updatedProfile = await updateMyNickname(nextNickname);
            const savedNickname = updatedProfile.nickname;
            setNicknameDraft(savedNickname);
            updateCurrentProfileIdentity(updatedProfile.nickname, updatedProfile.characterId);
            setIsEditingNickname(false);
            setNicknameCheckMessage("");
        } catch (error) {
            setNicknameCheckMessage(error instanceof Error ? error.message : "닉네임을 저장하지 못했습니다.");
        } finally {
            setIsSavingNickname(false);
        }
    };

    const cancelNicknameEdit = () => {
        setNicknameDraft(nickname);
        setIsEditingNickname(false);
        setCheckedNickname("");
        setNicknameCheckMessage("");
    };

    const changeCharacter = async (nextCharacterId: number) => {
        if (isUpdatingCharacter || nextCharacterId === characterId) return;

        setIsUpdatingCharacter(true);
        setCharacterUpdateError("");
        try {
            const updatedProfile = await updateMyCharacter(nextCharacterId);
            const updatedCharacterId = updatedProfile.characterId;
            const character = profileCharacters.find(({ id }) => id === updatedCharacterId);
            if (!character) throw new Error("변경된 캐릭터 정보를 확인하지 못했습니다.");

            updateCurrentProfileIdentity(updatedProfile.nickname, updatedCharacterId);
            setIsCharacterPickerOpen(false);
        } catch (error) {
            setCharacterUpdateError(error instanceof Error ? error.message : "캐릭터를 변경하지 못했습니다.");
        } finally {
            setIsUpdatingCharacter(false);
        }
    };

    const handleWithdrawAccount = async () => {
        if (isWithdrawing) return;

        setIsWithdrawing(true);
        try {
            await withdrawAccount();
            clearCurrentProfile();
            clearAuthSession();
            navigate("/login", { replace: true });
        } catch (error) {
            window.alert(error instanceof Error ? error.message : "회원 탈퇴를 처리하지 못했습니다.");
            setIsWithdrawing(false);
        }
    };

    return (
        <div className="mypage">
            <img
                className="mypage__background"
                src={activeTab === "profile" ? "/assets/backgrounds/mypage.png" : "/assets/backgrounds/mypage_quiz.png"}
                alt=""
            />
            <div className="mypage__overlay">
                <div className="mypage__brand" aria-label="주주 될래말래">
                    <img src="/assets/logo.png" alt="" />
                    <span>
                        배우고 투자하며,
                        <br />
                        더 멀리
                    </span>
                </div>

                <div className="mypage__quick-nav" role="navigation" aria-label="페이지 바로가기">
                    <button type="button" onClick={() => navigate("/main")}>
                        <img src="/assets/mypage/home.png" alt="" aria-hidden="true" />
                        <span>홈</span>
                    </button>
                    <button type="button" onClick={() => navigate("/game")}>
                        <img src="/assets/header/game.png" alt="" aria-hidden="true" />
                        <span>게임</span>
                    </button>
                    <button type="button" onClick={() => navigate("/stock")}>
                        <img src="/assets/header/stock.png" alt="" aria-hidden="true" />
                        <span>주식</span>
                    </button>
                </div>

                <div className="mypage__profile-menu">
                    <ProfileMenu balance={assetSummary ? `${assetSummary.availableCash.toLocaleString()}P` : "-"} />
                </div>

                <button className="mypage__tab mypage__tab--profile" type="button" onClick={() => setActiveTab("profile")} aria-pressed={activeTab === "profile"}><MypageIcon name="user" />내 프로필</button>
                <button className="mypage__tab mypage__tab--notes" type="button" onClick={() => setActiveTab("notes")} aria-pressed={activeTab === "notes"}><MypageIcon name="notes" />경제 오답노트</button>

                {activeTab === "profile" ? (
                    <>
                        <div className="mypage__section-title mypage__section-title--profile">
                            <MypageIcon name="user" />
                            <h1>프로필</h1>
                        </div>
                        {selectedCharacter ? (
                            <img className="mypage__profile-character" src={selectedCharacter.image} alt={`${selectedCharacter.name} 캐릭터`} />
                        ) : (
                            <div className="mypage__profile-character" aria-hidden="true" />
                        )}

                        <section className="mypage__identity" aria-label="사용자 정보">
                            {isEditingNickname ? (
                                <div className="mypage__nickname-editor">
                                    <input
                                        value={nicknameDraft}
                                        onChange={(event) => {
                                            setNicknameDraft(event.target.value);
                                            setCheckedNickname("");
                                            setNicknameCheckMessage("");
                                        }}
                                        onKeyDown={(event) => {
                                            if (event.key === "Enter") saveNickname();
                                            if (event.key === "Escape") cancelNicknameEdit();
                                        }}
                                        maxLength={20}
                                        autoFocus
                                        aria-label="닉네임"
                                    />
                                    <button type="button" onClick={() => void checkNickname()} disabled={isCheckingNickname || isSavingNickname}>
                                        {isCheckingNickname ? "확인 중" : "중복 확인"}
                                    </button>
                                    {nicknameCheckMessage && <small className="mypage__nickname-message">{nicknameCheckMessage}</small>}
                                </div>
                            ) : <strong>{nickname || "-"}</strong>}
                            <span className="mypage__identity-line"><MypageIcon name="mail" />{email}</span>
                            <span className="mypage__identity-line">가입일 {joinedAt}</span>
                        </section>

                        {isEditingNickname ? (
                            <>
                                <button
                                    className="mypage__change-character"
                                    type="button"
                                    onClick={() => {
                                        setCharacterUpdateError("");
                                        setIsCharacterPickerOpen(true);
                                    }}
                                >↻ 캐릭터 변경</button>
                                <div className="mypage__nickname-actions">
                                    <button type="button" onClick={() => void saveNickname()} disabled={isSavingNickname}>저장</button>
                                    <button type="button" onClick={cancelNicknameEdit} disabled={isSavingNickname}>취소</button>
                                </div>
                            </>
                        ) : (
                            <button
                                className="mypage__edit-profile"
                                type="button"
                                onClick={() => {
                                    setNicknameDraft(nickname);
                                    setCheckedNickname("");
                                    setNicknameCheckMessage("");
                                    setIsEditingNickname(true);
                                }}
                                aria-label="닉네임 및 캐릭터 수정"
                            ><MypageIcon name="pencil" /></button>
                        )}

                        <div className="mypage__section-title mypage__section-title--assets">
                            <img src="/assets/mypage/asset_summary.png" alt="" />
                            <h1>자산 현황</h1>
                        </div>
                        <section className="mypage__metric mypage__metric--assets">
                            <img className="mypage__metric-icon" src="/assets/mypage/total_assets.png" alt="" />
                            <span>총 자산</span><small>게임으로 얻은 코인 + 투자 원금 + 투자손익</small><strong>{assetSummary ? `${assetSummary.totalAsset.toLocaleString()}원` : "-"}</strong>
                        </section>
                        <section className="mypage__metric mypage__metric--rank">
                            <img className="mypage__metric-icon" src="/assets/mypage/ranking.png" alt="" />
                            <span className="mypage__rank-heading">현재 순위 <small className="mypage__rank-basis">(손익 기준)</small></span>
                            <strong>{rank === null ? "-" : `${rank}위`}</strong>
                            <RankAsOfTime />
                        </section>
                        <section className="mypage__metric mypage__metric--profit">
                            <img className="mypage__metric-icon" src="/assets/mypage/profit_loss.png" alt="" />
                            <span>총 주식 손익</span><strong>{formatStockPnl(assetSummary, hasHoldings)}</strong>
                        </section>
                        <section className="mypage__metric mypage__metric--rate">
                            <img className="mypage__metric-icon" src="/assets/mypage/return_rate.png" alt="" />
                            <span>총 주식 수익률</span><strong>{formatStockReturnRate(assetSummary, hasHoldings)}</strong>
                        </section>
                    </>
                ) : (
                    <WrongNoteList />
                )}

                {activeTab === "profile" && (
                    <button
                        className="mypage__withdraw"
                        type="button"
                        onClick={() => setIsWithdrawModalOpen(true)}
                        disabled={isWithdrawing}
                    >
                        <MypageIcon name="trash" />
                        {isWithdrawing ? "탈퇴 처리 중" : "회원 탈퇴"}
                    </button>
                )}

                {isWithdrawModalOpen && (
                    <div
                        className="mypage__withdraw-backdrop"
                        role="presentation"
                        onMouseDown={(event) => {
                            if (event.target === event.currentTarget && !isWithdrawing) setIsWithdrawModalOpen(false);
                        }}
                    >
                        <section className="mypage__withdraw-dialog" role="dialog" aria-modal="true" aria-labelledby="withdraw-title">
                            <h2 id="withdraw-title">정말 탈퇴하시겠어요?</h2>
                            <p>탈퇴 후 동일 계정으로 다시 가입할 수 있지만<br />기존 데이터는 복구되지 않습니다.</p>
                            <div className="mypage__withdraw-actions">
                                <button type="button" onClick={() => setIsWithdrawModalOpen(false)} disabled={isWithdrawing}>아니오</button>
                                <button type="button" onClick={() => void handleWithdrawAccount()} disabled={isWithdrawing}>
                                    {isWithdrawing ? "처리 중" : "예"}
                                </button>
                            </div>
                        </section>
                    </div>
                )}

                {isCharacterPickerOpen && (
                    <div
                        className="mypage__character-picker-backdrop"
                        role="presentation"
                        onMouseDown={(event) => {
                            if (event.target === event.currentTarget && !isUpdatingCharacter) setIsCharacterPickerOpen(false);
                        }}
                    >
                        <section className="mypage__character-picker" role="dialog" aria-modal="true" aria-labelledby="character-picker-title">
                            <button
                                className="mypage__character-picker-close"
                                type="button"
                                onClick={() => setIsCharacterPickerOpen(false)}
                                disabled={isUpdatingCharacter}
                                aria-label="캐릭터 선택 닫기"
                            >×</button>
                            <h2 id="character-picker-title">캐릭터 변경</h2>
                            <p>사용할 캐릭터를 선택해주세요.</p>
                            <div className="mypage__character-options">
                                {profileCharacters.map((character) => {
                                    const isCurrent = character.id === characterId;
                                    return (
                                        <button
                                            key={character.id}
                                            className={`mypage__character-option${isCurrent ? " is-current" : ""}`}
                                            type="button"
                                            onClick={() => void changeCharacter(character.id)}
                                            disabled={isUpdatingCharacter || isCurrent}
                                            aria-pressed={isCurrent}
                                        >
                                            <span className="mypage__character-option-image" aria-hidden="true">
                                                <img className="mypage__character-option-silhouette" src={character.silhouette} alt="" />
                                                <img className="mypage__character-option-reveal" src={character.image} alt="" />
                                            </span>
                                            <strong>{character.name}</strong>
                                            <span>{isCurrent ? "현재 캐릭터" : "선택하기"}</span>
                                        </button>
                                    );
                                })}
                            </div>
                            {characterUpdateError && <p className="mypage__character-picker-error" role="alert">{characterUpdateError}</p>}
                        </section>
                    </div>
                )}
            </div>
        </div>
    );
}
