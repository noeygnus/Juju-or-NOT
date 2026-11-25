package com.nhyh.joojoo.domain.user.entity;

/**
 * 회원 상태
 * - PENDING: 소셜 가입은 되었으나 온보딩(닉네임/캐릭터 선택)이 완료되지 않은 상태
 * - ACTIVE: 온보딩까지 완료된 정상 활성 상태
 * - WITHDRAWN: 회원 탈퇴 처리된 상태(소프트 삭제). 이력 데이터는 보존한다.
 */
public enum UserStatus {
    PENDING,
    ACTIVE,
    WITHDRAWN
}
