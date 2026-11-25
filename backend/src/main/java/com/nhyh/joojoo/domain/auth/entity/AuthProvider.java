package com.nhyh.joojoo.domain.auth.entity;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;

/**
 * 소셜 로그인 제공자.
 * provider 를 추가할 때 이 enum 에 값을 추가하고, 대응하는 OAuthClient 구현체를 등록한다.
 */
public enum AuthProvider {
    GOOGLE,
    SSAFY;

    /**
     * path variable 등 외부 문자열을 enum 으로 변환한다.
     * 알 수 없는 값이면 미지원 provider 로 처리한다.
     */
    public static AuthProvider from(String value) {
        if (value == null) {
            throw new CustomException(ErrorCode.UNSUPPORTED_PROVIDER);
        }
        try {
            return AuthProvider.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new CustomException(ErrorCode.UNSUPPORTED_PROVIDER);
        }
    }
}
