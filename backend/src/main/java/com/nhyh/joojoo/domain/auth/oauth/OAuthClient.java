package com.nhyh.joojoo.domain.auth.oauth;

import com.nhyh.joojoo.domain.auth.entity.AuthProvider;

/**
 * 소셜 로그인 provider 연동 포트.
 * provider 를 추가할 때 이 인터페이스를 구현한 @Component 를 만들면 자동으로 등록된다.
 */
public interface OAuthClient {

    /**
     * 이 구현체가 담당하는 provider.
     */
    AuthProvider provider();

    /**
     * authorization code 로 provider 와 통신해 사용자 정보를 조회한다.
     * code 가 유효하지 않으면 CustomException(OAUTH_CODE_INVALID) 을 던진다.
     */
    OAuthUserInfo fetch(String code);
}
