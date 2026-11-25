package com.nhyh.joojoo.domain.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/**
 * 소셜 로그인 요청.
 * 프론트 주도 방식이라 state 는 프론트가 검증하므로 서버 요청에는 포함하지 않는다.
 */
public record OAuthLoginRequest(

        @Schema(description = "소셜 인증 후 프론트가 리다이렉트로 수신한 authorization code (1회용)",
                example = "4/0AY0e-g7...")
        @NotBlank String code
) {
}
