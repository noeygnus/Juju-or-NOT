package com.nhyh.joojoo.domain.auth.oauth;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.nhyh.joojoo.domain.auth.entity.AuthProvider;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * SSAFY 소셜 로그인 연동.
 * authorization code → 토큰 교환 → userInfo 조회 순으로 사용자 정보를 가져온다.
 */
@Component
public class SsafyOAuthClient implements OAuthClient {

    private static final String GRANT_TYPE = "authorization_code";

    private final OAuthProperties.Provider config;
    private final RestClient restClient;

    public SsafyOAuthClient(OAuthProperties oAuthProperties) {
        this.config = oAuthProperties.get(AuthProvider.SSAFY);
        this.restClient = RestClient.create();
    }

    @Override
    public AuthProvider provider() {
        return AuthProvider.SSAFY;
    }

    @Override
    public OAuthUserInfo fetch(String code) {
        SsafyTokenResponse token = exchangeCode(code);
        SsafyUserInfoResponse userInfo = fetchUserInfo(token);
        return new OAuthUserInfo(userInfo.userId(), userInfo.email());
    }

    /**
     * authorization code 를 access token 으로 교환한다.
     * code 가 무효/만료/재사용이면 SSAFY 가 4xx 를 반환하며 OAUTH_CODE_INVALID 로 변환한다.
     */
    private SsafyTokenResponse exchangeCode(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", GRANT_TYPE);
        form.add("client_id", config.clientId());
        form.add("client_secret", config.clientSecret());
        form.add("redirect_uri", config.redirectUri());
        form.add("code", code);

        SsafyTokenResponse response = restClient.post()
                .uri(config.tokenUri())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new CustomException(ErrorCode.OAUTH_CODE_INVALID);
                })
                .body(SsafyTokenResponse.class);

        if (response == null || response.accessToken() == null) {
            throw new CustomException(ErrorCode.OAUTH_CODE_INVALID);
        }
        return response;
    }

    private SsafyUserInfoResponse fetchUserInfo(SsafyTokenResponse token) {
        SsafyUserInfoResponse userInfo = restClient.get()
                .uri(config.userinfoUri())
                .header(HttpHeaders.AUTHORIZATION, token.tokenType() + " " + token.accessToken())
                .retrieve()
                .body(SsafyUserInfoResponse.class);

        if (userInfo == null || userInfo.userId() == null) {
            throw new CustomException(ErrorCode.OAUTH_CODE_INVALID);
        }
        return userInfo;
    }

    private record SsafyTokenResponse(
            @JsonProperty("token_type") String tokenType,
            @JsonProperty("access_token") String accessToken
    ) {
    }

    private record SsafyUserInfoResponse(
            String userId,
            String email
    ) {
    }
}
