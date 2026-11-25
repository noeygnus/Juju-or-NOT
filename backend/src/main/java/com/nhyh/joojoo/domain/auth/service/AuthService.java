package com.nhyh.joojoo.domain.auth.service;

import com.nhyh.joojoo.domain.auth.dto.OAuthLoginRequest;
import com.nhyh.joojoo.domain.auth.entity.AuthProvider;
import com.nhyh.joojoo.domain.auth.entity.RefreshToken;
import com.nhyh.joojoo.domain.auth.entity.UserAuth;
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
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final int REFRESH_TOKEN_BYTE_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final OAuthClientResolver oAuthClientResolver;
    private final UserRepository userRepository;
    private final UserAuthRepository userAuthRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProvider jwtProvider;
    private final JwtProperties jwtProperties;

    /**
     * 소셜 로그인·회원가입.
     * provider 에서 사용자 정보를 조회해 기존 회원이면 로그인, 없으면 PENDING 회원으로 가입한 뒤
     * access token 과 refresh token 을 발급한다.
     */
    @Transactional
    public LoginResult login(String providerName, OAuthLoginRequest request) {
        AuthProvider provider = AuthProvider.from(providerName);
        OAuthUserInfo userInfo = oAuthClientResolver.resolve(provider).fetch(request.code());

        UserAuth existingAuth = userAuthRepository
                .findByProviderAndProviderUserId(provider, userInfo.providerUserId())
                .orElse(null);

        boolean isNewUser = (existingAuth == null);
        User user = (existingAuth != null)
                ? loadUser(existingAuth.getUserId())
                : registerUser(provider, userInfo);

        String accessToken = jwtProvider.createAccessToken(user.getId(), user.getStatus().name());
        String refreshToken = issueRefreshToken(user.getId());
        boolean onboardingRequired = (user.getStatus() == UserStatus.PENDING);

        return new LoginResult(
                isNewUser,
                onboardingRequired,
                accessToken,
                jwtProvider.getAccessTokenExpirationSeconds(),
                refreshToken,
                jwtProperties.refreshTokenExpiration()
        );
    }

    /**
     * refresh token 재발급(RTR). 쿠키로 전달된 원본 refresh token 을 해시로 대조·검증한 뒤,
     * 유효하면 기존 토큰을 폐기(회전)하고 새 access/refresh token 을 발급한다.
     * 저장 해시와 불일치하거나 만료된 토큰은 INVALID_REFRESH_TOKEN 으로 처리한다.
     */
    @Transactional
    public TokenRefreshResult reissue(String rawRefreshToken) {
        String tokenHash = hashToken(rawRefreshToken);
        RefreshToken refreshToken = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new CustomException(ErrorCode.INVALID_REFRESH_TOKEN));

        if (refreshToken.getExpiresAt().isBefore(Instant.now())) {
            throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        User user = userRepository.findById(refreshToken.getUserId())
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

        String newRawToken = generateRefreshTokenValue();
        String newTokenHash = hashToken(newRawToken);
        Instant expiresAt = Instant.now().plusSeconds(jwtProperties.refreshTokenExpiration());
        refreshToken.rotate(newTokenHash, expiresAt);

        String accessToken = jwtProvider.createAccessToken(user.getId(), user.getStatus().name());

        return new TokenRefreshResult(
                accessToken,
                jwtProvider.getAccessTokenExpirationSeconds(),
                newRawToken,
                jwtProperties.refreshTokenExpiration()
        );
    }

    /**
     * 로그아웃. 쿠키로 전달된 원본 refresh token 을 해시로 대조해 저장된 로그인 세션을 폐기한다.
     * 토큰이 없거나 이미 폐기된 경우에도 예외 없이 반환해 멱등하게 처리한다.
     */
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }

        String tokenHash = hashToken(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(tokenHash)
                .ifPresent(refreshTokenRepository::delete);
    }

    private User loadUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.INTERNAL_SERVER_ERROR));
    }

    /**
     * 신규 회원(PENDING)과 소셜 인증 정보를 생성한다.
     * 동시 가입 경합은 user_auth 의 (provider, provider_user_id) UNIQUE 제약이 최종적으로 방어한다.
     */
    private User registerUser(AuthProvider provider, OAuthUserInfo userInfo) {
        User user = userRepository.save(User.createPending());
        userAuthRepository.save(
                UserAuth.of(user.getId(), provider, userInfo.providerUserId(), userInfo.email()));
        return user;
    }

    /**
     * refresh token 을 발급한다. 원본은 반환(쿠키용)하고 해시만 저장하며, 회원당 1개로 유지(rotate)한다.
     */
    private String issueRefreshToken(Long userId) {
        String rawToken = generateRefreshTokenValue();
        String tokenHash = hashToken(rawToken);
        Instant expiresAt = Instant.now().plusSeconds(jwtProperties.refreshTokenExpiration());

        refreshTokenRepository.findByUserId(userId)
                .ifPresentOrElse(
                        token -> token.rotate(tokenHash, expiresAt),
                        () -> refreshTokenRepository.save(RefreshToken.issue(userId, tokenHash, expiresAt))
                );

        return rawToken;
    }

    private String generateRefreshTokenValue() {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException e) {
            throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
        }
    }
}
