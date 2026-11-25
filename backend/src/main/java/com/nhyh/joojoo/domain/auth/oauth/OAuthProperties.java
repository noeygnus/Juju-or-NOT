package com.nhyh.joojoo.domain.auth.oauth;

import com.nhyh.joojoo.domain.auth.entity.AuthProvider;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 소셜 로그인 provider 설정. (application.yaml 의 oauth.providers.* 바인딩)
 * provider 를 추가할 때 yaml 의 providers 하위에 항목만 추가하면 된다.
 */
@ConfigurationProperties(prefix = "oauth")
public record OAuthProperties(
        Map<String, Provider> providers
) {

    public record Provider(
            String clientId,
            String clientSecret,
            String redirectUri,
            String tokenUri,
            String userinfoUri
    ) {
    }

    /**
     * provider 별 설정을 조회한다. 설정이 없으면 미지원 provider 로 간주한다.
     */
    public Provider get(AuthProvider provider) {
        Provider config = providers.get(provider.name().toLowerCase());
        if (config == null) {
            throw new CustomException(ErrorCode.UNSUPPORTED_PROVIDER);
        }
        return config;
    }
}
