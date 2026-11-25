package com.nhyh.joojoo.domain.auth.service;

/**
 * 로그인 처리 결과. 컨트롤러가 응답 body 와 refresh token 쿠키를 구성하는 데 필요한 값을 담는다.
 * refreshToken 은 원본 값이며 쿠키로만 전달되고 저장되지 않는다(저장은 해시).
 */
public record LoginResult(
        boolean isNewUser,
        boolean onboardingRequired,
        String accessToken,
        long expiresIn,
        String refreshToken,
        long refreshTokenMaxAge
) {
}
