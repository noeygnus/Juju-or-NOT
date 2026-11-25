package com.nhyh.joojoo.domain.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.auth.entity.AuthProvider;
import com.nhyh.joojoo.domain.auth.entity.RefreshToken;
import com.nhyh.joojoo.domain.auth.entity.UserAuth;
import com.nhyh.joojoo.domain.auth.repository.RefreshTokenRepository;
import com.nhyh.joojoo.domain.auth.repository.UserAuthRepository;
import com.nhyh.joojoo.domain.ranking.service.UserPerformance;
import com.nhyh.joojoo.domain.portfolio.service.PortfolioSummaryService;
import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import com.nhyh.joojoo.domain.ranking.store.RankingStore;
import com.nhyh.joojoo.domain.user.dto.MyProfileResponse;
import com.nhyh.joojoo.domain.user.dto.NicknameAvailabilityResponse;
import com.nhyh.joojoo.domain.user.dto.ProfileSetupRequest;
import com.nhyh.joojoo.domain.user.dto.ProfileSetupResponse;
import com.nhyh.joojoo.domain.user.dto.ProfileUpdateRequest;
import com.nhyh.joojoo.domain.user.dto.ProfileUpdateResponse;
import com.nhyh.joojoo.domain.user.dto.WithdrawResponse;
import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.order.service.LimitOrderLifecycleService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final long USER_ID = 1L;
    private static final String NICKNAME = "주주";
    private static final long CHARACTER_ID = 1L;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private UserAuthRepository userAuthRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PortfolioSummaryService portfolioSummaryService;

    @Mock
    private RankingStore rankingStore;

    @Mock
    private LimitOrderLifecycleService limitOrderLifecycleService;

    @InjectMocks
    private UserService userService;

    private User pendingUser() {
        return User.createPending();
    }

    private User activeUser() {
        User user = User.createPending();
        ReflectionTestUtils.setField(user, "status", UserStatus.ACTIVE);
        return user;
    }

    private static final String EXISTING_NICKNAME = "기존닉";
    private static final long EXISTING_CHARACTER_ID = 0L;

    private User activeUserWithProfile() {
        User user = User.createPending();
        user.completeOnboarding(EXISTING_NICKNAME, EXISTING_CHARACTER_ID);
        return user;
    }

    @Test
    @DisplayName("정상 요청이면 닉네임·캐릭터가 저장되고 상태가 ACTIVE로 전환된다")
    void 정상_프로필_설정() {
        User user = pendingUser();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(userRepository.existsByNickname(NICKNAME)).willReturn(false);

        ProfileSetupResponse response =
                userService.setupProfile(USER_ID, new ProfileSetupRequest(NICKNAME, CHARACTER_ID));

        assertThat(response.status()).isEqualTo(UserStatus.ACTIVE.name());
        assertThat(user.getNickname()).isEqualTo(NICKNAME);
        assertThat(user.getCharacterId()).isEqualTo(CHARACTER_ID);
        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        then(userRepository).should().saveAndFlush(user);
    }

    @Test
    @DisplayName("닉네임 앞뒤 공백은 제거된 뒤 중복 검사·저장된다")
    void 닉네임_공백_제거() {
        User user = pendingUser();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(userRepository.existsByNickname(NICKNAME)).willReturn(false);

        userService.setupProfile(USER_ID, new ProfileSetupRequest("  주주  ", CHARACTER_ID));

        assertThat(user.getNickname()).isEqualTo(NICKNAME);
        then(userRepository).should().existsByNickname(NICKNAME);
    }

    @Test
    @DisplayName("사용자가 존재하지 않으면 USER_NOT_FOUND 예외가 발생한다")
    void 사용자_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() ->
                userService.setupProfile(USER_ID, new ProfileSetupRequest(NICKNAME, CHARACTER_ID)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);

        then(userRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("이미 ACTIVE 상태면 PROFILE_ALREADY_COMPLETED 예외가 발생한다")
    void 이미_설정_완료() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));

        assertThatThrownBy(() ->
                userService.setupProfile(USER_ID, new ProfileSetupRequest(NICKNAME, CHARACTER_ID)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.PROFILE_ALREADY_COMPLETED);

        then(userRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("닉네임이 null이거나 공백뿐이면 NICKNAME_REQUIRED 예외가 발생한다")
    void 닉네임_누락() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(pendingUser()));

        assertThatThrownBy(() ->
                userService.setupProfile(USER_ID, new ProfileSetupRequest(null, CHARACTER_ID)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.NICKNAME_REQUIRED);

        assertThatThrownBy(() ->
                userService.setupProfile(USER_ID, new ProfileSetupRequest("   ", CHARACTER_ID)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.NICKNAME_REQUIRED);
    }

    @Test
    @DisplayName("닉네임이 20자를 초과하면 INVALID_NICKNAME_LENGTH 예외가 발생한다")
    void 닉네임_길이_초과() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(pendingUser()));
        String tooLong = "가".repeat(21);

        assertThatThrownBy(() ->
                userService.setupProfile(USER_ID, new ProfileSetupRequest(tooLong, CHARACTER_ID)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_NICKNAME_LENGTH);
    }

    @Test
    @DisplayName("닉네임이 이미 사용 중이면 NICKNAME_ALREADY_EXISTS 예외가 발생한다")
    void 닉네임_중복() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(pendingUser()));
        given(userRepository.existsByNickname(NICKNAME)).willReturn(true);

        assertThatThrownBy(() ->
                userService.setupProfile(USER_ID, new ProfileSetupRequest(NICKNAME, CHARACTER_ID)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.NICKNAME_ALREADY_EXISTS);

        then(userRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("캐릭터 ID가 null이면 CHARACTER_REQUIRED 예외가 발생한다")
    void 캐릭터_누락() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(pendingUser()));
        given(userRepository.existsByNickname(NICKNAME)).willReturn(false);

        assertThatThrownBy(() ->
                userService.setupProfile(USER_ID, new ProfileSetupRequest(NICKNAME, null)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.CHARACTER_REQUIRED);
    }

    @Test
    @DisplayName("존재하지 않는 캐릭터 ID면 CHARACTER_NOT_FOUND 예외가 발생한다")
    void 캐릭터_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(pendingUser()));
        given(userRepository.existsByNickname(NICKNAME)).willReturn(false);

        assertThatThrownBy(() ->
                userService.setupProfile(USER_ID, new ProfileSetupRequest(NICKNAME, 3L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.CHARACTER_NOT_FOUND);

        then(userRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("동시 요청으로 DB 유일 제약을 위반하면 NICKNAME_ALREADY_EXISTS로 변환된다")
    void 동시_저장_유일제약_위반() {
        User user = pendingUser();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(userRepository.existsByNickname(NICKNAME)).willReturn(false);
        given(userRepository.saveAndFlush(user))
                .willThrow(new DataIntegrityViolationException("duplicate nickname"));

        assertThatThrownBy(() ->
                userService.setupProfile(USER_ID, new ProfileSetupRequest(NICKNAME, CHARACTER_ID)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.NICKNAME_ALREADY_EXISTS);
    }

    @Test
    @DisplayName("사용 가능한 닉네임이면 available=true 를 반환한다")
    void 닉네임_중복_확인_사용_가능() {
        given(userRepository.existsByNickname(NICKNAME)).willReturn(false);

        NicknameAvailabilityResponse response = userService.checkNicknameAvailability(NICKNAME);

        assertThat(response.nickname()).isEqualTo(NICKNAME);
        assertThat(response.available()).isTrue();
    }

    @Test
    @DisplayName("이미 사용 중인 닉네임이면 available=false 를 반환한다")
    void 닉네임_중복_확인_사용_중() {
        given(userRepository.existsByNickname(NICKNAME)).willReturn(true);

        NicknameAvailabilityResponse response = userService.checkNicknameAvailability(NICKNAME);

        assertThat(response.nickname()).isEqualTo(NICKNAME);
        assertThat(response.available()).isFalse();
    }

    @Test
    @DisplayName("닉네임 앞뒤 공백은 제거된 뒤 중복 검사하고 응답에 trim된 값이 담긴다")
    void 닉네임_중복_확인_공백_제거() {
        given(userRepository.existsByNickname(NICKNAME)).willReturn(false);

        NicknameAvailabilityResponse response = userService.checkNicknameAvailability("  주주  ");

        assertThat(response.nickname()).isEqualTo(NICKNAME);
        assertThat(response.available()).isTrue();
        then(userRepository).should().existsByNickname(NICKNAME);
    }

    @Test
    @DisplayName("닉네임이 null이거나 공백뿐이면 NICKNAME_REQUIRED 예외가 발생하고 조회하지 않는다")
    void 닉네임_중복_확인_닉네임_누락() {
        assertThatThrownBy(() -> userService.checkNicknameAvailability(null))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.NICKNAME_REQUIRED);

        assertThatThrownBy(() -> userService.checkNicknameAvailability("   "))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.NICKNAME_REQUIRED);

        then(userRepository).should(never()).existsByNickname(any());
    }

    @Test
    @DisplayName("닉네임이 20자를 초과하면 INVALID_NICKNAME_LENGTH 예외가 발생하고 조회하지 않는다")
    void 닉네임_중복_확인_길이_초과() {
        String tooLong = "가".repeat(21);

        assertThatThrownBy(() -> userService.checkNicknameAvailability(tooLong))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_NICKNAME_LENGTH);

        then(userRepository).should(never()).existsByNickname(any());
    }

    @Test
    @DisplayName("닉네임·캐릭터를 함께 수정하면 두 값이 모두 반영되고 응답에 담긴다")
    void 프로필_수정_닉네임_캐릭터_동시() {
        User user = activeUserWithProfile();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(userRepository.existsByNicknameAndIdNot(NICKNAME, USER_ID)).willReturn(false);

        ProfileUpdateResponse response =
                userService.updateProfile(USER_ID, new ProfileUpdateRequest(NICKNAME, CHARACTER_ID));

        assertThat(user.getNickname()).isEqualTo(NICKNAME);
        assertThat(user.getCharacterId()).isEqualTo(CHARACTER_ID);
        assertThat(response.nickname()).isEqualTo(NICKNAME);
        assertThat(response.characterId()).isEqualTo(CHARACTER_ID);
        then(userRepository).should().saveAndFlush(user);
    }

    @Test
    @DisplayName("닉네임만 전달하면 닉네임만 바뀌고 캐릭터는 기존 값을 유지한다")
    void 프로필_수정_닉네임만() {
        User user = activeUserWithProfile();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(userRepository.existsByNicknameAndIdNot(NICKNAME, USER_ID)).willReturn(false);

        ProfileUpdateResponse response =
                userService.updateProfile(USER_ID, new ProfileUpdateRequest(NICKNAME, null));

        assertThat(user.getNickname()).isEqualTo(NICKNAME);
        assertThat(user.getCharacterId()).isEqualTo(EXISTING_CHARACTER_ID);
        assertThat(response.nickname()).isEqualTo(NICKNAME);
        assertThat(response.characterId()).isEqualTo(EXISTING_CHARACTER_ID);
    }

    @Test
    @DisplayName("캐릭터만 전달하면 캐릭터만 바뀌고 닉네임은 기존 값을 유지하며 중복 검사를 하지 않는다")
    void 프로필_수정_캐릭터만() {
        User user = activeUserWithProfile();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));

        ProfileUpdateResponse response =
                userService.updateProfile(USER_ID, new ProfileUpdateRequest(null, CHARACTER_ID));

        assertThat(user.getNickname()).isEqualTo(EXISTING_NICKNAME);
        assertThat(user.getCharacterId()).isEqualTo(CHARACTER_ID);
        assertThat(response.nickname()).isEqualTo(EXISTING_NICKNAME);
        assertThat(response.characterId()).isEqualTo(CHARACTER_ID);
        then(userRepository).should(never()).existsByNicknameAndIdNot(any(), any());
    }

    @Test
    @DisplayName("닉네임·캐릭터가 모두 전달되지 않으면 PROFILE_UPDATE_REQUIRED 예외가 발생한다")
    void 프로필_수정_항목_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUserWithProfile()));

        assertThatThrownBy(() ->
                userService.updateProfile(USER_ID, new ProfileUpdateRequest(null, null)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.PROFILE_UPDATE_REQUIRED);

        then(userRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("현재 본인 닉네임과 동일한 값을 전달해도 정상 수정된다")
    void 프로필_수정_본인_닉네임_동일() {
        User user = activeUserWithProfile();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(userRepository.existsByNicknameAndIdNot(EXISTING_NICKNAME, USER_ID)).willReturn(false);

        ProfileUpdateResponse response =
                userService.updateProfile(USER_ID, new ProfileUpdateRequest(EXISTING_NICKNAME, null));

        assertThat(response.nickname()).isEqualTo(EXISTING_NICKNAME);
        then(userRepository).should().saveAndFlush(user);
    }

    @Test
    @DisplayName("다른 사용자가 사용 중인 닉네임이면 NICKNAME_ALREADY_EXISTS 예외가 발생한다")
    void 프로필_수정_닉네임_중복() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUserWithProfile()));
        given(userRepository.existsByNicknameAndIdNot(NICKNAME, USER_ID)).willReturn(true);

        assertThatThrownBy(() ->
                userService.updateProfile(USER_ID, new ProfileUpdateRequest(NICKNAME, null)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.NICKNAME_ALREADY_EXISTS);

        then(userRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("동시 요청으로 DB 유일 제약을 위반하면 NICKNAME_ALREADY_EXISTS로 변환된다")
    void 프로필_수정_동시_저장_유일제약_위반() {
        User user = activeUserWithProfile();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        given(userRepository.existsByNicknameAndIdNot(NICKNAME, USER_ID)).willReturn(false);
        given(userRepository.saveAndFlush(user))
                .willThrow(new DataIntegrityViolationException("duplicate nickname"));

        assertThatThrownBy(() ->
                userService.updateProfile(USER_ID, new ProfileUpdateRequest(NICKNAME, null)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.NICKNAME_ALREADY_EXISTS);
    }

    @Test
    @DisplayName("사용자가 존재하지 않으면 USER_NOT_FOUND 예외가 발생한다")
    void 프로필_수정_사용자_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() ->
                userService.updateProfile(USER_ID, new ProfileUpdateRequest(NICKNAME, CHARACTER_ID)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);

        then(userRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("아직 초기 설정을 완료하지 않은 PENDING 사용자면 USER_NOT_ACTIVE 예외가 발생한다")
    void 프로필_수정_미완료_사용자() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(pendingUser()));

        assertThatThrownBy(() ->
                userService.updateProfile(USER_ID, new ProfileUpdateRequest(NICKNAME, CHARACTER_ID)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);

        then(userRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("존재하지 않는 캐릭터 ID로 수정하면 CHARACTER_NOT_FOUND 예외가 발생한다")
    void 프로필_수정_캐릭터_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUserWithProfile()));

        assertThatThrownBy(() ->
                userService.updateProfile(USER_ID, new ProfileUpdateRequest(null, 3L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.CHARACTER_NOT_FOUND);

        then(userRepository).should(never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("닉네임이 공백뿐이면 NICKNAME_REQUIRED, 20자를 초과하면 INVALID_NICKNAME_LENGTH 예외가 발생한다")
    void 프로필_수정_닉네임_형식_오류() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUserWithProfile()));

        assertThatThrownBy(() ->
                userService.updateProfile(USER_ID, new ProfileUpdateRequest("   ", null)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.NICKNAME_REQUIRED);

        assertThatThrownBy(() ->
                userService.updateProfile(USER_ID, new ProfileUpdateRequest("가".repeat(21), null)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_NICKNAME_LENGTH);

        then(userRepository).should(never()).saveAndFlush(any());
    }

    private static final Instant JOINED_AT = Instant.parse("2026-09-03T01:00:00Z");
    private static final String EMAIL = "joojoo@example.com";

    private User profiledUser(Instant joinedAt) {
        User user = User.createPending();
        user.completeOnboarding(NICKNAME, CHARACTER_ID);
        ReflectionTestUtils.setField(user, "createdAt", joinedAt);
        return user;
    }

    private UserPerformance performance(long totalAsset, long totalPnl, BigDecimal totalReturnRate) {
        return new UserPerformance(totalAsset, 0L, BigDecimal.ZERO, totalPnl, totalReturnRate);
    }

    @Test
    @DisplayName("ACTIVE 사용자면 기본 정보와 자산·성과·순위가 소스 값 그대로 매핑되어 반환된다")
    void 프로필_조회_정상() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(profiledUser(JOINED_AT)));
        given(portfolioSummaryService.getPerformance(USER_ID))
                .willReturn(performance(10_500_000L, 500_000L, new BigDecimal("5.00")));
        given(userAuthRepository.findFirstByUserId(USER_ID))
                .willReturn(Optional.of(UserAuth.of(USER_ID, AuthProvider.GOOGLE, "google-123", EMAIL)));
        given(rankingStore.getMyRanking(RankingType.PROFIT, USER_ID))
                .willReturn(Optional.of(new RankingStore.RankingRow(27, CHARACTER_ID, NICKNAME, 500_000L,
                        new BigDecimal("5.00"))));

        MyProfileResponse response = userService.getMyProfile(USER_ID);

        assertThat(response.characterId()).isEqualTo(CHARACTER_ID);
        assertThat(response.nickname()).isEqualTo(NICKNAME);
        assertThat(response.email()).isEqualTo(EMAIL);
        assertThat(response.joinedAt()).isEqualTo(JOINED_AT);
        assertThat(response.totalAssets()).isEqualTo(10_500_000L);
        assertThat(response.profitLossRank()).isEqualTo(27);
        assertThat(response.totalStockProfitLoss()).isEqualTo(500_000L);
        assertThat(response.totalStockReturnRate()).isEqualByComparingTo("5.00");
    }

    @Test
    @DisplayName("계산기의 4자리 수익률은 화면 표기용 2자리로 반올림되어 반환된다")
    void 프로필_조회_수익률_2자리_반올림() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(profiledUser(JOINED_AT)));
        // 계산기는 정밀도를 위해 4자리로 낸다. 11.1149 → 11.11
        given(portfolioSummaryService.getPerformance(USER_ID))
                .willReturn(performance(10_500_000L, 500_000L, new BigDecimal("11.1149")));
        given(userAuthRepository.findFirstByUserId(USER_ID))
                .willReturn(Optional.of(UserAuth.of(USER_ID, AuthProvider.GOOGLE, "google-123", EMAIL)));
        given(rankingStore.getMyRanking(RankingType.PROFIT, USER_ID)).willReturn(Optional.empty());

        MyProfileResponse response = userService.getMyProfile(USER_ID);

        // scale 까지 검증(isEqualByComparingTo 는 스케일을 무시하므로 isEqualTo 로 반올림 여부를 확정).
        assertThat(response.totalStockReturnRate()).isEqualTo(new BigDecimal("11.11"));
    }

    @Test
    @DisplayName("손실 상태면 총 주식 손익과 수익률이 음수로 반환된다")
    void 프로필_조회_손실() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(profiledUser(JOINED_AT)));
        given(portfolioSummaryService.getPerformance(USER_ID))
                .willReturn(performance(9_650_000L, -350_000L, new BigDecimal("-3.50")));
        given(userAuthRepository.findFirstByUserId(USER_ID))
                .willReturn(Optional.of(UserAuth.of(USER_ID, AuthProvider.GOOGLE, "google-123", EMAIL)));
        given(rankingStore.getMyRanking(RankingType.PROFIT, USER_ID))
                .willReturn(Optional.of(new RankingStore.RankingRow(88, CHARACTER_ID, NICKNAME, -350_000L,
                        new BigDecimal("-3.50"))));

        MyProfileResponse response = userService.getMyProfile(USER_ID);

        assertThat(response.totalStockProfitLoss()).isEqualTo(-350_000L);
        assertThat(response.totalStockReturnRate()).isEqualByComparingTo("-3.50");
    }

    @Test
    @DisplayName("랭킹 스냅샷이 없으면 profitLossRank가 null로 반환된다")
    void 프로필_조회_순위_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(profiledUser(JOINED_AT)));
        given(portfolioSummaryService.getPerformance(USER_ID))
                .willReturn(performance(10_000_000L, 0L, BigDecimal.ZERO));
        given(userAuthRepository.findFirstByUserId(USER_ID))
                .willReturn(Optional.of(UserAuth.of(USER_ID, AuthProvider.GOOGLE, "google-123", EMAIL)));
        given(rankingStore.getMyRanking(RankingType.PROFIT, USER_ID)).willReturn(Optional.empty());

        MyProfileResponse response = userService.getMyProfile(USER_ID);

        assertThat(response.profitLossRank()).isNull();
    }

    @Test
    @DisplayName("소셜 인증 정보가 없으면 email이 null로 반환된다")
    void 프로필_조회_이메일_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(profiledUser(JOINED_AT)));
        given(portfolioSummaryService.getPerformance(USER_ID))
                .willReturn(performance(10_000_000L, 0L, BigDecimal.ZERO));
        given(userAuthRepository.findFirstByUserId(USER_ID)).willReturn(Optional.empty());
        given(rankingStore.getMyRanking(RankingType.PROFIT, USER_ID)).willReturn(Optional.empty());

        MyProfileResponse response = userService.getMyProfile(USER_ID);

        assertThat(response.email()).isNull();
    }

    @Test
    @DisplayName("사용자가 존재하지 않으면 USER_NOT_FOUND 예외가 발생하고 자산 현황을 조회하지 않는다")
    void 프로필_조회_사용자_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getMyProfile(USER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);

        then(portfolioSummaryService).should(never()).getPerformance(any());
    }

    @Test
    @DisplayName("온보딩 미완료 사용자면 자산 현황 조회에서 던진 USER_NOT_ACTIVE 예외가 전파된다")
    void 프로필_조회_미완료_사용자() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(pendingUser()));
        given(portfolioSummaryService.getPerformance(USER_ID))
                .willThrow(new CustomException(ErrorCode.USER_NOT_ACTIVE));

        assertThatThrownBy(() -> userService.getMyProfile(USER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);

        then(rankingStore).should(never()).getMyRanking(any(), any());
    }

    private User withdrawnUser() {
        User user = User.createPending();
        ReflectionTestUtils.setField(user, "status", UserStatus.WITHDRAWN);
        return user;
    }

    @Test
    @DisplayName("ACTIVE 사용자가 탈퇴하면 상태가 WITHDRAWN·닉네임이 해제되고 소셜 인증·리프레시 토큰이 삭제된다")
    void 정상_탈퇴() {
        User user = activeUserWithProfile();
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(user));
        RefreshToken refreshToken = RefreshToken.issue(USER_ID, "hash", Instant.now().plusSeconds(3600));
        given(refreshTokenRepository.findByUserId(USER_ID)).willReturn(Optional.of(refreshToken));

        WithdrawResponse response = userService.withdraw(USER_ID);

        assertThat(response.status()).isEqualTo(UserStatus.WITHDRAWN.name());
        assertThat(user.getStatus()).isEqualTo(UserStatus.WITHDRAWN);
        assertThat(user.getNickname()).isNull();
        then(userAuthRepository).should().deleteByUserId(USER_ID);
        then(refreshTokenRepository).should().delete(refreshToken);
        then(limitOrderLifecycleService).should().cancelAllPending(USER_ID);
    }

    @Test
    @DisplayName("온보딩 미완료 PENDING 사용자도 탈퇴할 수 있다")
    void 미완료_사용자_탈퇴() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(pendingUser()));
        given(refreshTokenRepository.findByUserId(USER_ID)).willReturn(Optional.empty());

        WithdrawResponse response = userService.withdraw(USER_ID);

        assertThat(response.status()).isEqualTo(UserStatus.WITHDRAWN.name());
        then(userAuthRepository).should().deleteByUserId(USER_ID);
    }

    @Test
    @DisplayName("리프레시 토큰이 없어도 탈퇴가 정상 처리된다")
    void 탈퇴_리프레시_토큰_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(refreshTokenRepository.findByUserId(USER_ID)).willReturn(Optional.empty());

        WithdrawResponse response = userService.withdraw(USER_ID);

        assertThat(response.status()).isEqualTo(UserStatus.WITHDRAWN.name());
        then(refreshTokenRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("사용자가 존재하지 않으면 USER_NOT_FOUND 예외가 발생하고 아무것도 삭제하지 않는다")
    void 탈퇴_사용자_없음() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> userService.withdraw(USER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_FOUND);

        then(userAuthRepository).should(never()).deleteByUserId(any());
        then(refreshTokenRepository).should(never()).findByUserId(any());
    }

    @Test
    @DisplayName("이미 탈퇴한 사용자가 다시 요청하면 멱등하게 WITHDRAWN을 반환하고 삭제를 재수행하지 않는다")
    void 탈퇴_멱등() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(withdrawnUser()));

        WithdrawResponse response = userService.withdraw(USER_ID);

        assertThat(response.status()).isEqualTo(UserStatus.WITHDRAWN.name());
        then(userAuthRepository).should(never()).deleteByUserId(any());
        then(refreshTokenRepository).should(never()).findByUserId(any());
        then(limitOrderLifecycleService).should(never()).cancelAllPending(any());
    }
}
