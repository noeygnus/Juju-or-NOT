package com.nhyh.joojoo.domain.user.service;

import com.nhyh.joojoo.domain.auth.entity.UserAuth;
import com.nhyh.joojoo.domain.auth.repository.RefreshTokenRepository;
import com.nhyh.joojoo.domain.auth.repository.UserAuthRepository;
import com.nhyh.joojoo.domain.portfolio.service.PortfolioSummaryService;
import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import com.nhyh.joojoo.domain.ranking.service.UserPerformance;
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
import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.order.service.LimitOrderLifecycleService;
import java.math.RoundingMode;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private static final int NICKNAME_MAX_LENGTH = 20;

    // 일단 캐릭터 3개라서 0, 1, 2
    private static final int MIN_INVALID_CHARACTER_ID = 3;

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final UserAuthRepository userAuthRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PortfolioSummaryService portfolioSummaryService;
    private final RankingStore rankingStore;
    private final LimitOrderLifecycleService limitOrderLifecycleService;

    /**
     * 초기 프로필 설정을 완료한다.
     * 사용자 상태·닉네임·캐릭터를 검증한 뒤 닉네임과 캐릭터를 저장하고 상태를 ACTIVE 로 전환한다.
     */
    @Transactional
    public ProfileSetupResponse setupProfile(Long userId, ProfileSetupRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

        if (user.getStatus() != UserStatus.PENDING) {
            throw new CustomException(ErrorCode.PROFILE_ALREADY_COMPLETED);
        }

        String nickname = validateNickname(request.nickname());

        if (userRepository.existsByNickname(nickname)) {
            throw new CustomException(ErrorCode.NICKNAME_ALREADY_EXISTS);
        }

        validateCharacter(request.characterId());

        user.completeOnboarding(nickname, request.characterId());

        try {
            // 동시에 같은 닉네임을 설정하는 요청은 DB 유일 제약 위반으로 걸러지므로,
            // 커밋 전에 flush 하여 제약 위반을 여기서 잡아 409 로 변환한다.
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new CustomException(ErrorCode.NICKNAME_ALREADY_EXISTS);
        }

        walletRepository.save(Wallet.createEmpty(user.getId()));

        return new ProfileSetupResponse(user.getStatus().name());
    }

    /**
     * 현재 로그인한 ACTIVE 사용자의 프로필을 수정한다.
     * nickname, characterId 중 전달된(non-null) 항목만 검증·수정하며, 미전달 항목은 기존 값을 유지한다.
     */
    @Transactional
    public ProfileUpdateResponse updateProfile(Long userId, ProfileUpdateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new CustomException(ErrorCode.USER_NOT_ACTIVE);
        }

        if (request.nickname() == null && request.characterId() == null) {
            throw new CustomException(ErrorCode.PROFILE_UPDATE_REQUIRED);
        }

        String nickname = null;
        if (request.nickname() != null) {
            nickname = validateNickname(request.nickname());
            if (userRepository.existsByNicknameAndIdNot(nickname, userId)) {
                throw new CustomException(ErrorCode.NICKNAME_ALREADY_EXISTS);
            }
        }

        if (request.characterId() != null) {
            validateCharacter(request.characterId());
        }

        user.updateProfile(nickname, request.characterId());

        try {
            // 동시에 같은 닉네임으로 수정하는 요청은 DB 유일 제약 위반으로 걸러지므로,
            // 커밋 전에 flush 하여 제약 위반을 여기서 잡아 409 로 변환한다.
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new CustomException(ErrorCode.NICKNAME_ALREADY_EXISTS);
        }

        return new ProfileUpdateResponse(user.getNickname(), user.getCharacterId());
    }

    /**
     * 현재 로그인한 사용자를 탈퇴 처리한다(소프트 삭제).
     * 사용자 상태를 WITHDRAWN 으로 전환하고 소셜 인증 정보와 로그인 세션을 폐기한다.
     * 대기 중인 지정가 예약(PENDING)은 선점을 해제하고 취소해, 탈퇴 후 체결되지 않도록 한다.
     * 이미 탈퇴한 사용자가 다시 요청하면 추가 변경 없이 멱등하게 현재 상태를 반환한다.
     */
    @Transactional
    public WithdrawResponse withdraw(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

        // 멱등: 이미 탈퇴한 사용자면 추가 변경 없이 현재 상태를 반환한다.
        if (user.getStatus() == UserStatus.WITHDRAWN) {
            return new WithdrawResponse(user.getStatus().name());
        }

        // 탈퇴 후 매처가 남은 예약을 체결하지 않도록 대기 예약을 모두 취소하고 선점을 해제한다.
        limitOrderLifecycleService.cancelAllPending(userId);
        // 상태 전이(WITHDRAWN) 및 닉네임 해제는 변경 감지로 반영된다.
        user.withdraw();
        // 동일 소셜 계정으로 재가입할 수 있도록 소셜 인증 정보를 삭제한다.
        userAuthRepository.deleteByUserId(userId);
        // 남은 로그인 세션(refresh token)을 폐기한다.
        refreshTokenRepository.findByUserId(userId)
                .ifPresent(refreshTokenRepository::delete);

        return new WithdrawResponse(user.getStatus().name());
    }

    /**
     * 닉네임 사용 가능 여부를 확인한다.
     * 앞뒤 공백을 제거하고 길이를 검증한 뒤, 이미 사용 중인지 조회한다.
     * 확인 시점의 결과이며 해당 닉네임을 예약하지는 않는다.
     */
    @Transactional(readOnly = true)
    public NicknameAvailabilityResponse checkNicknameAvailability(String rawNickname) {
        String nickname = validateNickname(rawNickname);
        boolean available = !userRepository.existsByNickname(nickname);
        return new NicknameAvailabilityResponse(nickname, available);
    }

    /**
     * 현재 로그인한 사용자의 프로필과 자산·투자 성과를 조회한다.
     * 총자산·총 주식 손익·총 주식 수익률은 랭킹과 동일한 계산기를 쓰는 자산 현황 조회를 재사용하고,
     * 손익 기준 순위는 랭킹 스냅샷에서 가져온다(스냅샷이 없으면 null).
     *
     * <p>사용자 미존재는 USER_NOT_FOUND(404)로 먼저 판정하고, 온보딩 미완료(비ACTIVE)는
     * 자산 현황 조회 내부의 활성 유저 가드가 USER_NOT_ACTIVE(403)로 처리한다.
     */
    @Transactional(readOnly = true)
    public MyProfileResponse getMyProfile(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

        // ACTIVE 검증 + 총자산/총손익/총수익률(누적 손익÷원금) 산출(비ACTIVE 면 여기서 USER_NOT_ACTIVE).
        UserPerformance performance = portfolioSummaryService.getPerformance(userId);

        String email = userAuthRepository.findFirstByUserId(userId)
                .map(UserAuth::getEmail)
                .orElse(null);

        Integer profitLossRank = rankingStore.getMyRanking(RankingType.PROFIT, userId)
                .map(RankingStore.RankingRow::rank)
                .orElse(null);

        // 수익률은 계산기가 4자리로 낸다. 화면 표기는 랭킹·자산현황과 동일하게 응답 레이어에서 2자리로 반올림한다.
        return new MyProfileResponse(
                user.getCharacterId(),
                user.getNickname(),
                email,
                user.getCreatedAt(),
                performance.totalAsset(),
                profitLossRank,
                performance.totalPnl(),
                performance.totalReturnRate().setScale(2, RoundingMode.HALF_UP));
    }

    private String validateNickname(String rawNickname) {
        if (rawNickname == null) {
            throw new CustomException(ErrorCode.NICKNAME_REQUIRED);
        }
        String nickname = rawNickname.trim();
        if (nickname.isEmpty()) {
            throw new CustomException(ErrorCode.NICKNAME_REQUIRED);
        }
        if (nickname.length() > NICKNAME_MAX_LENGTH) {
            throw new CustomException(ErrorCode.INVALID_NICKNAME_LENGTH);
        }
        return nickname;
    }

    private void validateCharacter(Long characterId) {
        if (characterId == null) {
            throw new CustomException(ErrorCode.CHARACTER_REQUIRED);
        }
        if (characterId >= MIN_INVALID_CHARACTER_ID) {
            throw new CustomException(ErrorCode.CHARACTER_NOT_FOUND);
        }
    }
}
