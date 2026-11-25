package com.nhyh.joojoo.domain.user.controller;

import com.nhyh.joojoo.domain.user.dto.MyProfileResponse;
import com.nhyh.joojoo.domain.user.dto.NicknameAvailabilityResponse;
import com.nhyh.joojoo.domain.user.dto.ProfileSetupRequest;
import com.nhyh.joojoo.domain.user.dto.ProfileSetupResponse;
import com.nhyh.joojoo.domain.user.dto.ProfileUpdateRequest;
import com.nhyh.joojoo.domain.user.dto.ProfileUpdateResponse;
import com.nhyh.joojoo.domain.user.dto.WithdrawResponse;
import com.nhyh.joojoo.domain.user.service.UserService;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "User", description = "사용자 프로필 API")
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    // 로그아웃과 동일하게 refresh token 쿠키를 삭제하기 위한 속성. (AuthController 의 쿠키 발급 속성과 일치해야 브라우저가 제거한다)
    private static final String REFRESH_TOKEN_COOKIE_PATH = "/api/v1/auth";
    private static final String SAME_SITE_LAX = "Lax";

    private final UserService userService;
    // AuthController 의 refresh 쿠키 이름과 동일해야 브라우저가 삭제한다. (설정으로 분리)
    private final String refreshCookieName;

    public UserController(UserService userService,
            @Value("${auth.refresh-cookie-name:refreshToken}") String refreshCookieName) {
        this.userService = userService;
        this.refreshCookieName = refreshCookieName;
    }

    /**
     * 현재 로그인한 사용자의 닉네임·캐릭터를 설정하여 초기 프로필 설정을 완료한다.
     */
    @Operation(
            summary = "초기 프로필 설정",
            description = """
                    현재 로그인한 사용자의 닉네임과 캐릭터를 설정하여 초기 프로필 설정을 완료한다.
                    닉네임 중복 여부와 캐릭터 존재 여부를 검증한 뒤 사용자 상태를 ACTIVE 로 변경한다.
                    사용자 ID 는 access token 에서 추출하며, 요청 본문으로 받지 않는다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "초기 프로필 설정 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "닉네임 누락(NICKNAME_REQUIRED)·길이 오류(INVALID_NICKNAME_LENGTH)·캐릭터 누락(CHARACTER_REQUIRED)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 정보 무효(UNAUTHORIZED)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "사용자 없음(USER_NOT_FOUND)·캐릭터 없음(CHARACTER_NOT_FOUND)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "닉네임 중복(NICKNAME_ALREADY_EXISTS)·프로필 설정 완료됨(PROFILE_ALREADY_COMPLETED)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류(INTERNAL_SERVER_ERROR)")
    })
    @PatchMapping("/me/profile")
    public ResponseEntity<ApiResponse<ProfileSetupResponse>> setupProfile(
            @CurrentUserId Long userId,
            @RequestBody ProfileSetupRequest request
    ) {
        ProfileSetupResponse body = userService.setupProfile(userId, request);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "초기 프로필 설정이 완료되었습니다.", body));
    }

    /**
     * 현재 로그인한 사용자의 기본 정보와 자산·투자 성과를 조회한다.
     */
    @Operation(
            summary = "내 프로필 조회",
            description = """
                    현재 로그인한 ACTIVE 사용자의 기본 정보(캐릭터·닉네임·이메일·가입일)와
                    자산·투자 성과(총자산·손익 기준 순위·총 주식 손익·총 주식 수익률)를 조회한다.
                    총자산·총 주식 손익·총 주식 수익률은 자산 현황과 동일한 계산 기준을 사용하며,
                    손익 기준 순위는 랭킹 스냅샷 기준이고 스냅샷이 없으면 null 로 반환한다.
                    온보딩 미완료(비 ACTIVE) 사용자는 USER_NOT_ACTIVE(403)로 응답한다.
                    사용자 ID 는 access token 에서 추출하며, 요청 본문으로 받지 않는다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "내 프로필 조회 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 정보 무효(UNAUTHORIZED)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "초기 프로필 설정 미완료 사용자(USER_NOT_ACTIVE)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "사용자 없음(USER_NOT_FOUND)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류(INTERNAL_SERVER_ERROR)")
    })
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<MyProfileResponse>> getMyProfile(
            @CurrentUserId Long userId
    ) {
        MyProfileResponse body = userService.getMyProfile(userId);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "내 프로필을 조회했습니다.", body));
    }

    /**
     * 현재 로그인한 사용자를 탈퇴 처리한다(소프트 삭제).
     */
    @Operation(
            summary = "회원 탈퇴",
            description = """
                    현재 로그인한 사용자를 탈퇴 처리한다(소프트 삭제).
                    사용자 상태를 WITHDRAWN 으로 전환하고 소셜 인증 정보와 로그인 세션(refresh token)을 폐기한다.
                    거래·랭킹 등 이력 데이터는 무결성 유지를 위해 보존한다.
                    소셜 인증 정보를 삭제하므로 동일 소셜 계정으로 다시 신규 가입할 수 있다.
                    이미 탈퇴한 사용자가 다시 요청해도 동일하게 200(멱등)을 반환하며,
                    응답과 함께 refresh token 쿠키를 삭제한다. 사용자 ID 는 access token 에서 추출한다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "회원 탈퇴 성공(이미 탈퇴한 경우 포함, 멱등)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 정보 무효(UNAUTHORIZED)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "사용자 없음(USER_NOT_FOUND)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류(INTERNAL_SERVER_ERROR)")
    })
    @DeleteMapping("/me")
    public ResponseEntity<ApiResponse<WithdrawResponse>> withdraw(
            @CurrentUserId Long userId
    ) {
        WithdrawResponse body = userService.withdraw(userId);

        ResponseCookie deleteCookie = buildDeleteRefreshTokenCookie();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, deleteCookie.toString())
                .body(ApiResponse.success(HttpStatus.OK.value(), "회원 탈퇴가 완료되었습니다.", body));
    }

    /**
     * 현재 로그인한 사용자의 프로필(닉네임·캐릭터)을 수정한다.
     * nickname, characterId 중 전달된 항목만 수정하며 미전달 항목은 기존 값을 유지한다.
     */
    @Operation(
            summary = "사용자 프로필 수정",
            description = """
                    현재 로그인한 ACTIVE 사용자의 닉네임·캐릭터를 부분 수정한다.
                    nickname, characterId 중 전달된 항목만 수정하고, 미전달 항목은 기존 값을 유지한다.
                    두 항목이 모두 누락되면 PROFILE_UPDATE_REQUIRED 를 반환한다.
                    닉네임 중복 검사 시 현재 로그인 사용자는 제외하며, 수정 완료 후의 전체 프로필을 반환한다.
                    사용자 ID 는 access token 에서 추출하며, 요청 본문으로 받지 않는다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "프로필 수정 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "수정 항목 없음(PROFILE_UPDATE_REQUIRED)·닉네임 누락(NICKNAME_REQUIRED)·길이 오류(INVALID_NICKNAME_LENGTH)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인 정보 무효(UNAUTHORIZED)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "403", description = "초기 프로필 설정 미완료 사용자(USER_NOT_ACTIVE)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "사용자 없음(USER_NOT_FOUND)·캐릭터 없음(CHARACTER_NOT_FOUND)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "닉네임 중복(NICKNAME_ALREADY_EXISTS)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류(INTERNAL_SERVER_ERROR)")
    })
    @PatchMapping("/me")
    public ResponseEntity<ApiResponse<ProfileUpdateResponse>> updateProfile(
            @CurrentUserId Long userId,
            @RequestBody ProfileUpdateRequest request
    ) {
        ProfileUpdateResponse body = userService.updateProfile(userId, request);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "프로필이 수정되었습니다.", body));
    }

    /**
     * 입력한 닉네임의 사용 가능 여부를 확인한다.
     * 이미 사용 중인 닉네임도 정상 조회 결과이므로 200 으로 반환한다.
     */
    @Operation(
            summary = "닉네임 중복 확인",
            description = """
                    입력한 닉네임의 사용 가능 여부를 확인한다.
                    앞뒤 공백을 제거한 뒤 길이(1~20자)를 검증하고 중복 여부를 조회한다.
                    이미 사용 중인 닉네임도 정상 조회 결과이므로 200 으로 반환하며, available 값으로 구분한다.
                    확인 시점의 결과이며 해당 닉네임을 예약하지는 않는다.
                    """
    )
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "닉네임 사용 가능 여부 조회 성공(available 로 구분)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "닉네임 누락(NICKNAME_REQUIRED)·길이 오류(INVALID_NICKNAME_LENGTH)"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류(INTERNAL_SERVER_ERROR)")
    })
    @GetMapping("/nickname-availability")
    public ResponseEntity<ApiResponse<NicknameAvailabilityResponse>> checkNicknameAvailability(
            @RequestParam(required = false) String nickname
    ) {
        NicknameAvailabilityResponse body = userService.checkNicknameAvailability(nickname);
        String message = body.available() ? "사용 가능한 닉네임입니다." : "이미 사용 중인 닉네임입니다.";

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), message, body));
    }

    /**
     * refresh token 쿠키를 삭제(Max-Age=0)하는 쿠키를 생성한다.
     * 로그인·로그아웃(AuthController)이 발급한 쿠키와 동일한 name·path·속성이어야 브라우저가 제거한다.
     */
    private ResponseCookie buildDeleteRefreshTokenCookie() {
        return ResponseCookie.from(refreshCookieName, "")
                .httpOnly(true)
                .secure(true)
                .sameSite(SAME_SITE_LAX)
                .path(REFRESH_TOKEN_COOKIE_PATH)
                .maxAge(0)
                .build();
    }
}
