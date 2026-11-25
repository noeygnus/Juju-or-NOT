package com.nhyh.joojoo.domain.user.service;

import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * "온보딩을 마친 활성 사용자만 허용"하는 공용 가드.
 * 여러 도메인 서비스가 각자 복제하던 활성 유저 검증을 한 곳으로 모은다.
 */
@Component
@RequiredArgsConstructor
public class ActiveUserGuard {

    private final UserRepository userRepository;

    /** 활성(ACTIVE) 사용자면 그 User 를 반환하고, 없거나 비활성이면 USER_NOT_ACTIVE 를 던진다. */
    public User requireActive(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_ACTIVE));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new CustomException(ErrorCode.USER_NOT_ACTIVE);
        }
        return user;
    }
}
