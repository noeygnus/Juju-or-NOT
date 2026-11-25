package com.nhyh.joojoo.domain.auth.oauth;

/**
 * provider 로부터 조회한, 우리 서비스가 필요로 하는 최소 사용자 정보.
 * providerUserId 는 해당 provider 내에서 유저를 유일하게 식별하는 값(Google 의 sub 등).
 */
public record OAuthUserInfo(
        String providerUserId,
        String email
) {
}
