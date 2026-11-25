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
 * Google 소셜 로그인 연동.
 * authorization code → 토큰 교환 → userinfo 조회 순으로 사용자 정보를 가져온다.
 */
@Component
public class GoogleOAuthClient implements OAuthClient {

    private static final String GRANT_TYPE = "authorization_code";

    private final OAuthProperties.Provider config;
    private final RestClient restClient;

    public GoogleOAuthClient(OAuthProperties oAuthProperties) {
        this.config = oAuthProperties.get(AuthProvider.GOOGLE);
        this.restClient = RestClient.create();
    }

    @Override
    public AuthProvider provider() {
        return AuthProvider.GOOGLE;
    }

    @Override
    public OAuthUserInfo fetch(String code) {
        GoogleTokenResponse token = exchangeCode(code);
        GoogleUserInfoResponse userInfo = fetchUserInfo(token.accessToken());
        return new OAuthUserInfo(userInfo.sub(), userInfo.email());
    }

    /**
     * authorization code 를 access token 으로 교환한다.
     * code 가 무효/만료/재사용이면 Google 이 4xx 를 반환하며 OAUTH_CODE_INVALID 로 변환한다.
     */
    private GoogleTokenResponse exchangeCode(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", config.clientId());
        form.add("client_secret", config.clientSecret());
        form.add("redirect_uri", config.redirectUri());
        form.add("grant_type", GRANT_TYPE);

        GoogleTokenResponse response = restClient.post()
                .uri(config.tokenUri())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .onStatus(HttpStatusCode::is4xxClientError, (req, res) -> {
                    throw new CustomException(ErrorCode.OAUTH_CODE_INVALID);
                })
                .body(GoogleTokenResponse.class);

        if (response == null || response.accessToken() == null) {
            throw new CustomException(ErrorCode.OAUTH_CODE_INVALID);
        }
        return response;
    }

    private GoogleUserInfoResponse fetchUserInfo(String accessToken) {
        GoogleUserInfoResponse userInfo = restClient.get()
                .uri(config.userinfoUri())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .retrieve()
                .body(GoogleUserInfoResponse.class);

        if (userInfo == null || userInfo.sub() == null) {
            throw new CustomException(ErrorCode.OAUTH_CODE_INVALID);
        }
        return userInfo;
    }

    private record GoogleTokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("id_token") String idToken
    ) {
    }

    private record GoogleUserInfoResponse(
            String sub,
            String email
    ) {
    }
}
