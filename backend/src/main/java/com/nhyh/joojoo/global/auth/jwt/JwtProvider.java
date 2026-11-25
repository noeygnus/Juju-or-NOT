package com.nhyh.joojoo.global.auth.jwt;

import com.nhyh.joojoo.global.auth.TokenValidator;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;

import lombok.Getter;
import org.springframework.stereotype.Component;

/**
 * JWT access token 발급 및 검증.
 * refresh token 은 JWT 가 아니라 임의 문자열(해시 저장)이므로 여기서 다루지 않는다.
 * TokenValidator 를 구현해 WebSocket(STOMP) 인증 등 다른 모듈의 토큰 검증 포트를 제공한다.
 */
@Component
public class JwtProvider implements TokenValidator {

    private static final String CLAIM_STATUS = "status";

    private final SecretKey secretKey;
    /**
     * -- GETTER --
     *  access token 만료까지의 시간(초). 응답의 expiresIn 값으로 사용한다.
     */
    @Getter
    private final long accessTokenExpirationSeconds;

    public JwtProvider(JwtProperties jwtProperties) {
        this.secretKey = Keys.hmacShaKeyFor(jwtProperties.secret().getBytes(StandardCharsets.UTF_8));
        this.accessTokenExpirationSeconds = jwtProperties.accessTokenExpiration();
    }

    /**
     * access token 을 발급한다. subject 는 userId, status 클레임에 회원 상태를 담는다.
     */
    public String createAccessToken(Long userId, String status) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(accessTokenExpirationSeconds);

        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_STATUS, status)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(secretKey)
                .compact();
    }

    /**
     * access token 을 검증하고 userId 를 반환한다. 유효하지 않으면 UNAUTHORIZED 예외를 던진다.
     * (TokenValidator 포트 구현 — WebSocket 인증 등에서 사용)
     */
    @Override
    public Long validateAndGetUserId(String accessToken) {
        try {
            return Long.valueOf(parseClaims(accessToken).getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }
    }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
