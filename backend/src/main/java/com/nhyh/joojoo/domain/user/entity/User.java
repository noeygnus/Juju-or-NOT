package com.nhyh.joojoo.domain.user.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "user_id")
    private Long id;

    // 온보딩 완료 전에는 null 이며, 온보딩 시 설정된다.
    @Column(name = "nickname", length = 50)
    private String nickname;

    @Column(name = "character_id")
    private Long characterId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UserStatus status;

    private User(UserStatus status) {
        this.status = status;
    }

    /**
     * 소셜 가입 직후의 회원을 생성한다. 온보딩 전이므로 상태는 PENDING.
     */
    public static User createPending() {
        return new User(UserStatus.PENDING);
    }

    /**
     * 초기 프로필 설정을 완료한다. 닉네임과 캐릭터를 설정하고 상태를 ACTIVE 로 전환한다.
     */
    public void completeOnboarding(String nickname, Long characterId) {
        this.nickname = nickname;
        this.characterId = characterId;
        this.status = UserStatus.ACTIVE;
    }

    /**
     * 프로필을 부분 수정한다. null 이 아닌 항목만 반영하며 상태는 변경하지 않는다.
     */
    public void updateProfile(String nickname, Long characterId) {
        if (nickname != null) {
            this.nickname = nickname;
        }
        if (characterId != null) {
            this.characterId = characterId;
        }
    }

    /**
     * 회원 탈퇴 처리(소프트 삭제). 상태를 WITHDRAWN 으로 전환하고,
     * 닉네임 UNIQUE 제약의 재사용을 위해 닉네임을 해제한다.
     */
    public void withdraw() {
        this.status = UserStatus.WITHDRAWN;
        this.nickname = null;
    }
}
