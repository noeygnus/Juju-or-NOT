package com.nhyh.joojoo.domain.auth.repository;

import com.nhyh.joojoo.domain.auth.entity.AuthProvider;
import com.nhyh.joojoo.domain.auth.entity.UserAuth;
import com.nhyh.joojoo.domain.auth.entity.UserAuthId;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAuthRepository extends JpaRepository<UserAuth, UserAuthId> {

    Optional<UserAuth> findByProviderAndProviderUserId(AuthProvider provider, String providerUserId);

    Optional<UserAuth> findFirstByUserId(Long userId);

    /** 회원 탈퇴 시 해당 사용자의 모든 소셜 인증 정보를 삭제한다. (복합키라 userId 기준 일괄 삭제) */
    void deleteByUserId(Long userId);
}
