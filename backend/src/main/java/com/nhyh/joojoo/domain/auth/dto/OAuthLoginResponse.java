package com.nhyh.joojoo.domain.auth.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 소셜 로그인 응답 body.
 * refresh token 은 body 에 포함하지 않고 HttpOnly 쿠키로만 내려준다.
 */
public record OAuthLoginResponse(

        @Schema(description = "이번 요청으로 신규 가입되었는지 여부 (통계·환영 화면 용도)", example = "false")
        @JsonProperty("isNewUser") boolean isNewUser,

        @Schema(description = "온보딩 화면 이동 필요 여부 (status=PENDING과 동일, 프론트 라우팅 분기 기준)", example = "false")
        boolean onboardingRequired,

        @Schema(description = "JWT access token", example = "eyJhbGci...")
        String accessToken,

        @Schema(description = "access token 만료까지 남은 시간(초)", example = "1800")
        long expiresIn
) {
}
