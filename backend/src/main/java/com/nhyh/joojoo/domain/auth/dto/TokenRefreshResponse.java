package com.nhyh.joojoo.domain.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 토큰 재발급 응답 body.
 * access token 과 refresh token 은 HttpOnly 쿠키로 내려주므로, refresh token 원본은 body 에 포함하지 않는다.
 */
public record TokenRefreshResponse(

        @Schema(description = "새로 발급된 JWT access token", example = "eyJhbGci...")
        String accessToken,

        @Schema(description = "access token 만료까지 남은 시간(초)", example = "1800")
        long accessTokenExpiresIn,

        @Schema(description = "refresh token 만료까지 남은 시간(초)", example = "1209600")
        long refreshTokenExpiresIn
) {
}
