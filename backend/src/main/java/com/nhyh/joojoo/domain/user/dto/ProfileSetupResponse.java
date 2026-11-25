package com.nhyh.joojoo.domain.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 초기 프로필 설정 응답.
 */
public record ProfileSetupResponse(

        @Schema(description = "프로필 설정 완료 후 사용자 상태", example = "ACTIVE")
        String status
) {
}
