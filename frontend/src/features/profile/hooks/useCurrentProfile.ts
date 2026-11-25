import { useEffect, useSyncExternalStore } from "react";
import { getAuthSession } from "../../auth/authStorage";
import { getMyProfile, type MyProfile } from "../api/profile";

const avatarIdsByCharacterId: Record<number, string> = {
    0: "h",
    1: "l",
    2: "t",
};

const avatarImages: Record<string, string> = {
    h: "/assets/profile/h_.png",
    l: "/assets/profile/l_.png",
    t: "/assets/profile/t_.png",
};

let currentProfile: MyProfile | null = null;
let currentAccessToken: string | null = null;
let pendingRequest: { token: string; promise: Promise<MyProfile | null> } | null = null;
let requestSequence = 0;
let authSessionListenerInstalled = false;
const listeners = new Set<() => void>();

function emitChange() {
    listeners.forEach((listener) => listener());
}

function cacheIdentity(nickname: string, characterId: number) {
    const avatarId = avatarIdsByCharacterId[characterId];
    localStorage.setItem("profileNickname", nickname);
    localStorage.setItem("profileCharacterId", String(characterId));
    if (avatarId) localStorage.setItem("profileAvatarId", avatarId);
    else localStorage.removeItem("profileAvatarId");
}

function commitProfile(profile: MyProfile, accessToken: string) {
    currentProfile = profile;
    currentAccessToken = accessToken;
    cacheIdentity(profile.nickname, profile.characterId);
    emitChange();
}

function subscribe(listener: () => void) {
    listeners.add(listener);
    return () => listeners.delete(listener);
}

function getSnapshot() {
    const activeToken = getAuthSession()?.accessToken ?? null;
    return activeToken === currentAccessToken ? currentProfile : null;
}

function ensureAuthSessionListener() {
    if (authSessionListenerInstalled) return;
    authSessionListenerInstalled = true;
    window.addEventListener("auth-session-change", () => {
        const activeToken = getAuthSession()?.accessToken ?? null;
        if (!activeToken) {
            clearCurrentProfile();
            return;
        }
        const profileTokenChanged = currentProfile && currentAccessToken !== activeToken;
        const requestTokenChanged = pendingRequest && pendingRequest.token !== activeToken;
        if (profileTokenChanged || requestTokenChanged) {
            requestSequence += 1;
            pendingRequest = null;
            currentProfile = null;
            currentAccessToken = null;
            emitChange();
            void refreshCurrentProfile();
        }
    });
}

export function getProfileAvatarId(characterId: number | null | undefined) {
    return characterId === null || characterId === undefined ? undefined : avatarIdsByCharacterId[characterId];
}

export function getProfileAvatarSrc(characterId: number | null | undefined) {
    const avatarId = getProfileAvatarId(characterId);
    return avatarId ? avatarImages[avatarId] : undefined;
}

export function refreshCurrentProfile(): Promise<MyProfile | null> {
    const accessToken = getAuthSession()?.accessToken;
    if (!accessToken) {
        clearCurrentProfile();
        return Promise.resolve(null);
    }
    if (currentProfile && currentAccessToken === accessToken) return Promise.resolve(currentProfile);
    if (pendingRequest?.token === accessToken) return pendingRequest.promise;

    const requestId = ++requestSequence;
    const promise = getMyProfile()
        .then((profile) => {
            const activeToken = getAuthSession()?.accessToken;
            if (!activeToken || requestId !== requestSequence) return null;
            commitProfile(profile, activeToken);
            return profile;
        })
        .catch(() => null)
        .finally(() => {
            if (pendingRequest?.token === accessToken) pendingRequest = null;
        });
    pendingRequest = { token: accessToken, promise };
    return promise;
}

export function updateCurrentProfileIdentity(nickname: string, characterId: number) {
    cacheIdentity(nickname, characterId);
    if (currentProfile) {
        currentProfile = { ...currentProfile, nickname, characterId };
        emitChange();
    }
}

export function clearCurrentProfile() {
    requestSequence += 1;
    pendingRequest = null;
    currentProfile = null;
    currentAccessToken = null;
    localStorage.removeItem("profileNickname");
    localStorage.removeItem("profileAvatarId");
    localStorage.removeItem("profileCharacterId");
    emitChange();
}

export function useCurrentProfile() {
    const profile = useSyncExternalStore(subscribe, getSnapshot, () => null);
    useEffect(() => {
        ensureAuthSessionListener();
        void refreshCurrentProfile();
    }, []);
    return profile;
}
