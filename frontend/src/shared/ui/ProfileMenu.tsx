import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router";
import { clearAuthSession } from "../../features/auth/authStorage";
import { logout as logoutFromServer } from "../../features/auth/authApi";
import { clearCurrentProfile, getProfileAvatarSrc, useCurrentProfile } from "../../features/profile/hooks/useCurrentProfile";

interface ProfileMenuProps {
    balance?: string;
}

export function ProfileMenu({ balance }: ProfileMenuProps) {
    const [isOpen, setIsOpen] = useState(false);
    const profile = useCurrentProfile();
    const avatarSrc = getProfileAvatarSrc(profile?.characterId);
    const menuRef = useRef<HTMLDivElement>(null);
    const navigate = useNavigate();

    useEffect(() => {
        const closeOnOutsideClick = (event: MouseEvent) => {
            if (!menuRef.current?.contains(event.target as Node)) setIsOpen(false);
        };
        const closeOnEscape = (event: KeyboardEvent) => {
            if (event.key === "Escape") setIsOpen(false);
        };
        document.addEventListener("mousedown", closeOnOutsideClick);
        document.addEventListener("keydown", closeOnEscape);
        return () => {
            document.removeEventListener("mousedown", closeOnOutsideClick);
            document.removeEventListener("keydown", closeOnEscape);
        };
    }, []);

    const logout = async () => {
        try {
            await logoutFromServer();
        } finally {
            clearCurrentProfile();
            clearAuthSession();
            navigate("/login", { replace: true });
        }
    };

    return (
        <div className="profile-menu" ref={menuRef}>
            <button
                className="profile-menu__trigger"
                type="button"
                aria-expanded={isOpen}
                aria-controls="profile-menu-list"
                onClick={() => setIsOpen((open) => !open)}
            >
                {avatarSrc ? (
                    <img className="profile-menu__avatar" src={avatarSrc} alt="" />
                ) : (
                    <span className="profile-menu__avatar profile-menu__avatar--empty" aria-hidden="true" />
                )}
                <strong>{profile?.nickname || "-"}</strong>
                {balance && (
                    <b className="profile-menu__balance">
                        <img className="profile-menu__balance-icon" src="/assets/mypage/total_assets.png" alt="" aria-hidden="true" />
                        {balance}
                    </b>
                )}
                <img
                    className={`profile-menu__arrow${isOpen ? " is-open" : ""}`}
                    src="/assets/profile/chevron.png"
                    alt=""
                    aria-hidden="true"
                />
            </button>

            {isOpen && (
                <div className="profile-menu__list" id="profile-menu-list">
                    <button type="button" onClick={() => navigate("/mypage")}>
                        <img className="profile-menu__list-icon" src="/assets/profile/mypage.png" alt="" aria-hidden="true" />
                        <span>마이페이지</span>
                    </button>
                    <button type="button" className="profile-menu__list-item--danger" onClick={logout}>
                        <img className="profile-menu__list-icon" src="/assets/profile/logout.png" alt="" aria-hidden="true" />
                        <span>로그아웃</span>
                    </button>
                </div>
            )}
        </div>
    );
}
