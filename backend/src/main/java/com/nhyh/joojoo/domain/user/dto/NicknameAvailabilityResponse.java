package com.nhyh.joojoo.domain.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 닉네임 중복 확인 응답.
 */
public record NicknameAvailabilityResponse(

        @Schema(description = "중복 여부를 확인한 닉네임", example = "주주")
        String nickname,

        @Schema(description = "닉네임 사용 가능 여부", example = "true")
        boolean available
) {
}
