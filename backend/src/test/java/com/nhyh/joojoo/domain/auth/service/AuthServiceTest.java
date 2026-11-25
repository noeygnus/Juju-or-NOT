package com.nhyh.joojoo.domain.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.auth.dto.OAuthLoginRequest;
import com.nhyh.joojoo.domain.auth.entity.AuthProvider;
import com.nhyh.joojoo.domain.auth.entity.RefreshToken;
import com.nhyh.joojoo.domain.auth.entity.UserAuth;
import com.nhyh.joojoo.domain.auth.oauth.OAuthClient;
import com.nhyh.joojoo.domain.auth.oauth.OAuthClientResolver;
import com.nhyh.joojoo.domain.auth.oauth.OAuthUserInfo;
import com.nhyh.joojoo.domain.auth.repository.RefreshTokenRepository;
import com.nhyh.joojoo.domain.auth.repository.UserAuthRepository;
import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.global.auth.jwt.JwtProperties;
import com.nhyh.joojoo.global.auth.jwt.JwtProvider;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final long ACCESS_TOKEN_EXPIRATION = 1800L;
    private static final long REFRESH_TOKEN_EXPIRATION = 1209600L;
    private static final String CODE = "auth-code";
    private static final String PROVIDER_USER_ID = "google-sub-123";
    private static final String EMAIL = "user@example.com";
    private static final String ACCESS_TOKEN = "issued-access-token";
    private static final String RAW_REFRESH_TOKEN = "raw-refresh-token";

    @Mock
    private OAuthClientResolver oAuthClientResolver;
    @Mock
    private UserRepository userRepository;
    @Mock
    private UserAuthRepository userAuthRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private JwtProvider jwtProvider;
    @Mock
    private OAuthClient oAuthClient;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        JwtProperties jwtProperties =
                new JwtProperties("test-secret-key-test-secret-key-1234", ACCESS_TOKEN_EXPIRATION, REFRESH_TOKEN_EXPIRATION);
        authService = new AuthService(
                oAuthClientResolver, userRepository, userAuthRepository,
                refreshTokenRepository, jwtProvider, jwtProperties);
    }

    private User createUser(Long id, UserStatus status) {
        User user = User.createPending();
        ReflectionTestUtils.setField(user, "id", id);
        ReflectionTestUtils.setField(user, "status", status);
        return user;
    }

    private void givenGoogleReturnsUserInfo() {
        given(oAuthClientResolver.resolve(AuthProvider.GOOGLE)).willReturn(oAuthClient);
        given(oAuthClient.fetch(CODE)).willReturn(new OAuthUserInfo(PROVIDER_USER_ID, EMAIL));
    }

    @Test
    @DisplayName("기존 회원이 로그인하면 신규가입이 아니며 access token이 발급된다")
    void 기존_회원_로그인() {
        givenGoogleReturnsUserInfo();
        given(userAuthRepository.findByProviderAndProviderUserId(AuthProvider.GOOGLE, PROVIDER_USER_ID))
                .willReturn(Optional.of(UserAuth.of(1L, AuthProvider.GOOGLE, PROVIDER_USER_ID, EMAIL)));
        given(userRepository.findById(1L)).willReturn(Optional.of(createUser(1L, UserStatus.ACTIVE)));
        given(refreshTokenRepository.findByUserId(1L))
                .willReturn(Optional.of(RefreshToken.issue(1L, "old-hash", Instant.now())));
        given(jwtProvider.createAccessToken(1L, UserStatus.ACTIVE.name())).willReturn(ACCESS_TOKEN);
        given(jwtProvider.getAccessTokenExpirationSeconds()).willReturn(ACCESS_TOKEN_EXPIRATION);

        LoginResult result = authService.login("google", new OAuthLoginRequest(CODE));

        assertThat(result.isNewUser()).isFalse();
        assertThat(result.onboardingRequired()).isFalse();
        assertThat(result.accessToken()).isEqualTo(ACCESS_TOKEN);
        assertThat(result.expiresIn()).isEqualTo(ACCESS_TOKEN_EXPIRATION);
        assertThat(result.refreshToken()).isNotBlank();
        then(userRepository).should(never()).save(any());
        then(userAuthRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("신규 소셜 계정으로 로그인하면 PENDING 회원과 UserAuth가 생성되고 isNewUser는 true다")
    void 신규_회원_가입() {
        givenGoogleReturnsUserInfo();
        given(userAuthRepository.findByProviderAndProviderUserId(AuthProvider.GOOGLE, PROVIDER_USER_ID))
                .willReturn(Optional.empty());
        given(userRepository.save(any(User.class))).willReturn(createUser(1L, UserStatus.PENDING));
        given(refreshTokenRepository.findByUserId(1L)).willReturn(Optional.empty());
        given(jwtProvider.createAccessToken(1L, UserStatus.PENDING.name())).willReturn(ACCESS_TOKEN);
        given(jwtProvider.getAccessTokenExpirationSeconds()).willReturn(ACCESS_TOKEN_EXPIRATION);

        LoginResult result = authService.login("google", new OAuthLoginRequest(CODE));

        assertThat(result.isNewUser()).isTrue();
        assertThat(result.onboardingRequired()).isTrue();
        assertThat(result.accessToken()).isEqualTo(ACCESS_TOKEN);

        ArgumentCaptor<UserAuth> userAuthCaptor = ArgumentCaptor.forClass(UserAuth.class);
        then(userAuthRepository).should().save(userAuthCaptor.capture());
        UserAuth savedAuth = userAuthCaptor.getValue();
        assertThat(savedAuth.getUserId()).isEqualTo(1L);
        assertThat(savedAuth.getProvider()).isEqualTo(AuthProvider.GOOGLE);
        assertThat(savedAuth.getProviderUserId()).isEqualTo(PROVIDER_USER_ID);
    }

    @Test
    @DisplayName("지원하지 않는 provider면 UNSUPPORTED_PROVIDER 예외가 발생한다")
    void 미지원_provider() {
        assertThatThrownBy(() -> authService.login("kakao", new OAuthLoginRequest(CODE)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.UNSUPPORTED_PROVIDER);

        then(oAuthClientResolver).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("authorization code가 유효하지 않으면 OAUTH_CODE_INVALID 예외가 전파된다")
    void 유효하지_않은_code() {
        given(oAuthClientResolver.resolve(AuthProvider.GOOGLE)).willReturn(oAuthClient);
        given(oAuthClient.fetch(CODE)).willThrow(new CustomException(ErrorCode.OAUTH_CODE_INVALID));

        assertThatThrownBy(() -> authService.login("google", new OAuthLoginRequest(CODE)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.OAUTH_CODE_INVALID);

        then(userRepository).should(never()).save(any());
        then(refreshTokenRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("재로그인 시 기존 refresh token은 중복 저장 없이 갱신(rotate)된다")
    void refresh_token_갱신() {
        givenGoogleReturnsUserInfo();
        given(userAuthRepository.findByProviderAndProviderUserId(AuthProvider.GOOGLE, PROVIDER_USER_ID))
                .willReturn(Optional.of(UserAuth.of(1L, AuthProvider.GOOGLE, PROVIDER_USER_ID, EMAIL)));
        given(userRepository.findById(1L)).willReturn(Optional.of(createUser(1L, UserStatus.ACTIVE)));
        RefreshToken existingToken = RefreshToken.issue(1L, "old-hash", Instant.now());
        given(refreshTokenRepository.findByUserId(1L)).willReturn(Optional.of(existingToken));
        given(jwtProvider.createAccessToken(1L, UserStatus.ACTIVE.name())).willReturn(ACCESS_TOKEN);
        given(jwtProvider.getAccessTokenExpirationSeconds()).willReturn(ACCESS_TOKEN_EXPIRATION);

        authService.login("google", new OAuthLoginRequest(CODE));

        assertThat(existingToken.getTokenHash()).isNotEqualTo("old-hash");
        assertThat(existingToken.getTokenHash()).hasSize(64);
        then(refreshTokenRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("온보딩 미완료(PENDING) 회원이 로그인하면 onboardingRequired가 true다")
    void 온보딩_미완료_회원_로그인() {
        givenGoogleReturnsUserInfo();
        given(userAuthRepository.findByProviderAndProviderUserId(AuthProvider.GOOGLE, PROVIDER_USER_ID))
                .willReturn(Optional.of(UserAuth.of(1L, AuthProvider.GOOGLE, PROVIDER_USER_ID, EMAIL)));
        given(userRepository.findById(1L)).willReturn(Optional.of(createUser(1L, UserStatus.PENDING)));
        given(refreshTokenRepository.findByUserId(1L)).willReturn(Optional.empty());
        given(jwtProvider.createAccessToken(1L, UserStatus.PENDING.name())).willReturn(ACCESS_TOKEN);
        given(jwtProvider.getAccessTokenExpirationSeconds()).willReturn(ACCESS_TOKEN_EXPIRATION);

        LoginResult result = authService.login("google", new OAuthLoginRequest(CODE));

        assertThat(result.isNewUser()).isFalse();
        assertThat(result.onboardingRequired()).isTrue();
    }

    @Test
    @DisplayName("유효한 refresh token으로 재발급하면 기존 토큰이 회전되고 새 access token이 발급된다")
    void 토큰_재발급_성공() {
        RefreshToken storedToken = RefreshToken.issue(1L, "old-hash", Instant.now().plusSeconds(3600));
        given(refreshTokenRepository.findByTokenHash(anyString())).willReturn(Optional.of(storedToken));
        given(userRepository.findById(1L)).willReturn(Optional.of(createUser(1L, UserStatus.ACTIVE)));
        given(jwtProvider.createAccessToken(1L, UserStatus.ACTIVE.name())).willReturn(ACCESS_TOKEN);
        given(jwtProvider.getAccessTokenExpirationSeconds()).willReturn(ACCESS_TOKEN_EXPIRATION);

        TokenRefreshResult result = authService.reissue(RAW_REFRESH_TOKEN);

        assertThat(result.accessToken()).isEqualTo(ACCESS_TOKEN);
        assertThat(result.accessTokenExpiresIn()).isEqualTo(ACCESS_TOKEN_EXPIRATION);
        assertThat(result.refreshToken()).isNotBlank();
        assertThat(result.refreshTokenExpiresIn()).isEqualTo(REFRESH_TOKEN_EXPIRATION);
        assertThat(storedToken.getTokenHash()).isNotEqualTo("old-hash");
        assertThat(storedToken.getTokenHash()).hasSize(64);
        then(refreshTokenRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("저장된 해시와 일치하는 refresh token이 없으면 INVALID_REFRESH_TOKEN 예외가 발생한다")
    void 재발급_저장된_토큰_없음() {
        given(refreshTokenRepository.findByTokenHash(anyString())).willReturn(Optional.empty());

        assertThatThrownBy(() -> authService.reissue(RAW_REFRESH_TOKEN))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);

        then(userRepository).should(never()).findById(any());
    }

    @Test
    @DisplayName("만료된 refresh token으로 재발급하면 INVALID_REFRESH_TOKEN 예외가 발생한다")
    void 재발급_만료된_토큰() {
        RefreshToken expiredToken = RefreshToken.issue(1L, "old-hash", Instant.now().minusSeconds(1));
        given(refreshTokenRepository.findByTokenHash(anyString())).willReturn(Optional.of(expiredToken));

        assertThatThrownBy(() -> authService.reissue(RAW_REFRESH_TOKEN))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_REFRESH_TOKEN);

        then(userRepository).should(never()).findById(any());
        assertThat(expiredToken.getTokenHash()).isEqualTo("old-hash");
    }

    @Test
    @DisplayName("refresh token은 유효하지만 사용자가 존재하지 않으면 USER_NOT_FOUND 예외가 발생한다")
    void 재발급_사용자_없음() {
        RefreshToken storedToken = RefreshToken.issue(1L, "old-hash", Instant.now().plusSeconds(3600));
        given(refreshTokenRepository.findByTokenHash(anyString())).willReturn(Optional.of(storedToken));
        given(userRepository.findById(1L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> authService.reissue(RAW_REFRESH_TOKEN))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);

        assertThat(storedToken.getTokenHash()).isEqualTo("old-hash");
    }

    @Test
    @DisplayName("유효한 refresh token으로 로그아웃하면 저장된 로그인 세션이 폐기된다")
    void 로그아웃_성공() {
        RefreshToken storedToken = RefreshToken.issue(1L, "stored-hash", Instant.now().plusSeconds(3600));
        given(refreshTokenRepository.findByTokenHash(anyString())).willReturn(Optional.of(storedToken));

        authService.logout(RAW_REFRESH_TOKEN);

        then(refreshTokenRepository).should().delete(storedToken);
    }

    @Test
    @DisplayName("이미 폐기되어 저장소에 없는 refresh token으로 로그아웃해도 예외 없이 멱등하게 성공한다")
    void 로그아웃_토큰_없음_멱등() {
        given(refreshTokenRepository.findByTokenHash(anyString())).willReturn(Optional.empty());

        authService.logout(RAW_REFRESH_TOKEN);

        then(refreshTokenRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("refresh token 쿠키가 없으면 저장소 조회 없이 멱등하게 성공한다")
    void 로그아웃_쿠키_없음_멱등() {
        authService.logout(null);

        then(refreshTokenRepository).should(never()).findByTokenHash(any());
        then(refreshTokenRepository).should(never()).delete(any());
    }
}
