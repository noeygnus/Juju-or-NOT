package com.nhyh.joojoo.domain.auth.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원의 소셜 인증 정보. (user_id, provider) 복합 키.
 * (provider, provider_user_id) 조합으로 기존 가입 여부를 판별한다.
 */
@Entity
@Table(
        name = "user_auth",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_auth_provider_provider_user_id",
                columnNames = {"provider", "provider_user_id"}
        )
)
@IdClass(UserAuthId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserAuth extends BaseEntity {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "provider", length = 20)
    private AuthProvider provider;

    @Column(name = "provider_user_id", nullable = false, length = 255)
    private String providerUserId;

    @Column(name = "email", length = 255)
    private String email;

    private UserAuth(Long userId, AuthProvider provider, String providerUserId, String email) {
        this.userId = userId;
        this.provider = provider;
        this.providerUserId = providerUserId;
        this.email = email;
    }

    public static UserAuth of(Long userId, AuthProvider provider, String providerUserId, String email) {
        return new UserAuth(userId, provider, providerUserId, email);
    }
}
