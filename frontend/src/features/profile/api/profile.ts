import { apiGet, apiPatch } from "../../stock/api/httpClient";

export interface MyProfile {
    characterId: number;
    nickname: string;
    email: string;
    joinedAt: string;
    totalAssets: number;
    profitLossRank: number | null;
    totalStockProfitLoss: number;
    totalStockReturnRate: number;
}

interface ProfileUpdateResponse {
    nickname: string;
    characterId: number;
}

export function getMyProfile(): Promise<MyProfile> {
    return apiGet<MyProfile>("/api/v1/users/me");
}

export function updateMyCharacter(characterId: number): Promise<ProfileUpdateResponse> {
    return apiPatch<ProfileUpdateResponse>("/api/v1/users/me", { characterId });
}

export function updateMyNickname(nickname: string): Promise<ProfileUpdateResponse> {
    return apiPatch<ProfileUpdateResponse>("/api/v1/users/me", { nickname });
}
