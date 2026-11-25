package com.nhyh.joojoo.domain.auth.controller;

import com.nhyh.joojoo.domain.auth.dto.OAuthLoginRequest;
import com.nhyh.joojoo.domain.auth.dto.OAuthLoginResponse;
import com.nhyh.joojoo.domain.auth.dto.TokenRefreshResponse;
import com.nhyh.joojoo.domain.auth.service.AuthService;
import com.nhyh.joojoo.domain.auth.service.LoginResult;
import com.nhyh.joojoo.domain.auth.service.TokenRefreshResult;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Auth", description = "소셜 회원가입·로그인 API")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private static final String COOKIE_PATH = "/api/v1/auth";
    private static final String SAME_SITE_LAX = "Lax";

    private final AuthService authService;
    // refresh token 쿠키 이름. 운영/staging 같은 도메인 공존 시 충돌하지 않도록 설정으로 분리한다.
    private final String refreshCookieName;

    public AuthController(AuthService authService,
            @Value("${auth.refresh-cookie-name:refreshToken}") String refreshCookieName) {
        this.authService = authService;
        this.refreshCookieName = refreshCookieName;
    }

    /**
     * refresh token HttpOnly 쿠키를 생성한다. 로그인·재발급이 동일한 속성으로 발급한다.
     */
    private ResponseCookie buildRefreshTokenCookie(String value, long maxAgeSeconds) {
        return ResponseCookie.from(refreshCookieName, value)
                .httpOnly(true)
                .secure(true)
                .sameSite(SAME_SITE_LAX)
                .path(COOKIE_PATH)
                .maxAge(maxAgeSeconds)
                .build();
    }

    /**
     * 요청 쿠키에서 refresh token 값을 읽는다. 쿠키 이름이 설정값(런타임)이라
     * 컴파일 상수를 요구하는 @CookieValue 대신 요청에서 직접 찾는다.
     */
    private String extractRefreshToken(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (refreshCookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /**
     * 소셜 회원가입·로그인. 신규 가입이면 201, 기존 회원 로그인이면 200.
     * refresh token 은 HttpOnly 쿠키로만 내려준다.
     */
    @Operation(
            summary = "소셜 회원가입·로그인",
            description = """
                    프론트가 소셜 provider(google, ssafy)에서 발급받은 authorization code 로 로그인한다.
                    연결된 회원이 없으면 자동으로 PENDING 회원을 생성한다(신규=201, 기존=200).
                    access token 은 body 로, refresh token 은 HttpOnly 쿠키로 내려준다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "기존 회원 로그인 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "신규 회원 가입 및 로그인 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "지원하지 않는 provider(UNSUPPORTED_PROVIDER) 또는 요청 형식 오류(INVALID_REQUEST)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "authorization code 무효·만료·재사용(OAUTH_CODE_INVALID)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류(INTERNAL_SERVER_ERROR)")
    })
    @PostMapping("/oauth2/{provider}")
    public ResponseEntity<ApiResponse<OAuthLoginResponse>> oauthLogin(
            @Parameter(description = "소셜 로그인 제공자", example = "google")
            @PathVariable String provider,
            @Valid @RequestBody OAuthLoginRequest request
    ) {
        LoginResult result = authService.login(provider, request);

        ResponseCookie refreshTokenCookie =
                buildRefreshTokenCookie(result.refreshToken(), result.refreshTokenMaxAge());

        HttpStatus status = result.isNewUser() ? HttpStatus.CREATED : HttpStatus.OK;
        String message = result.isNewUser() ? "회원가입이 완료되었습니다." : "로그인이 완료되었습니다.";

        OAuthLoginResponse body = new OAuthLoginResponse(
                result.isNewUser(),
                result.onboardingRequired(),
                result.accessToken(),
                result.expiresIn()
        );

        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.toString())
                .body(ApiResponse.success(status.value(), message, body));
    }

    /**
     * Access/Refresh Token 재발급. HttpOnly 쿠키로 전달된 refresh token 을 검증하고
     * RTR 을 적용해 새 access/refresh token 을 발급한다. refresh token 은 HttpOnly 쿠키로만 갱신한다.
     */
    @Operation(
            summary = "Access/Refresh Token 재발급",
            description = """
                    HttpOnly 쿠키로 전달된 refresh token 을 검증하고 RTR 을 적용해
                    새 access token(body)과 refresh token(HttpOnly 쿠키)을 발급한다.
                    기존 refresh token 은 재발급과 동시에 폐기된다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "토큰 재발급 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "refresh token 쿠키가 없음(REFRESH_TOKEN_REQUIRED)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "refresh token 만료·변조·폐기 또는 서버 저장 정보 불일치(INVALID_REFRESH_TOKEN)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "사용자가 존재하지 않음(USER_NOT_FOUND)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류(INTERNAL_SERVER_ERROR)")
    })
    @PostMapping("/token/refresh")
    public ResponseEntity<ApiResponse<TokenRefreshResponse>> reissueToken(
            HttpServletRequest request
    ) {
        String refreshToken = extractRefreshToken(request);
        if (!StringUtils.hasText(refreshToken)) {
            throw new CustomException(ErrorCode.REFRESH_TOKEN_REQUIRED);
        }

        TokenRefreshResult result = authService.reissue(refreshToken);

        ResponseCookie refreshTokenCookie =
                buildRefreshTokenCookie(result.refreshToken(), result.refreshTokenExpiresIn());

        TokenRefreshResponse body = new TokenRefreshResponse(
                result.accessToken(),
                result.accessTokenExpiresIn(),
                result.refreshTokenExpiresIn()
        );

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.toString())
                .body(ApiResponse.success(HttpStatus.OK.value(), "토큰이 재발급되었습니다.", body));
    }

    /**
     * 로그아웃. HttpOnly 쿠키로 전달된 refresh token 을 기준으로 저장된 로그인 세션을 폐기하고
     * refresh token 쿠키를 삭제(Max-Age=0)한다. Access token 은 요구하지 않으며,
     * 쿠키가 없거나 이미 폐기된 경우에도 멱등하게 성공을 반환한다.
     */
    @Operation(
            summary = "로그아웃",
            description = """
                    HttpOnly 쿠키로 전달된 refresh token 을 기준으로 저장된 로그인 세션을 폐기하고
                    refresh token 쿠키를 삭제한다. Access token 은 요구하지 않으며,
                    쿠키가 없거나 이미 폐기된 경우에도 멱등하게 성공(200)을 반환한다.
                    Access token 은 프론트가 메모리·Local Storage 에서 직접 삭제한다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "로그아웃 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류(INTERNAL_SERVER_ERROR)")
    })
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            HttpServletRequest request
    ) {
        String refreshToken = extractRefreshToken(request);
        authService.logout(refreshToken);

        ResponseCookie deleteCookie = buildRefreshTokenCookie("", 0);

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, deleteCookie.toString())
                .body(ApiResponse.success(HttpStatus.OK.value(), "로그아웃되었습니다."));
    }
}
