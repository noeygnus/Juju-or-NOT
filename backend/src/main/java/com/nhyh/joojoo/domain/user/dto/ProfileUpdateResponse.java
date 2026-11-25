package com.nhyh.joojoo.domain.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 프로필 수정 응답. 수정 완료 후의 전체 프로필 정보를 담는다.
 */
public record ProfileUpdateResponse(

        @Schema(description = "수정 후 닉네임", example = "주식왕")
        String nickname,

        @Schema(description = "수정 후 캐릭터 ID", example = "1")
        Long characterId
) {
}
