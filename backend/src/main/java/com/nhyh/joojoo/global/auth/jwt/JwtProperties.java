package com.nhyh.joojoo.global.auth.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 설정 값. (application.yaml 의 jwt.* 바인딩)
 * 만료 시간 단위는 초(second).
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(
        String secret,
        long accessTokenExpiration,
        long refreshTokenExpiration
) {
}
