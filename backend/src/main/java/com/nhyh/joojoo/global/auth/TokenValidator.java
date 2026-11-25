package com.nhyh.joojoo.global.auth;

/**
 * Access Token 검증 포트.
 * 실제 JWT 파싱/서명검증 구현은 인증 담당 모듈에서 Bean으로 제공한다.
 */
public interface TokenValidator {

    /**
     * Access Token을 검증하고, 유효하면 사용자 식별자(userId)를 반환한다.
     * 유효하지 않으면 CustomException(UNAUTHORIZED)을 던진다.
     */
    Long validateAndGetUserId(String accessToken);
}
