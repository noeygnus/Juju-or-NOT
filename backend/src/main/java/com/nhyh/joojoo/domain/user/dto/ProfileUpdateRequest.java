package com.nhyh.joojoo.domain.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 프로필 수정 요청.
 * nickname, characterId 중 전달된(non-null) 항목만 수정한다.
 * 형식 검증은 필드별 에러코드를 위해 Service 계층에서 수행한다.
 */
public record ProfileUpdateRequest(

        @Schema(description = "변경할 닉네임 (1~20자, 앞뒤 공백 제거 후 검증). 미전달 시 기존 값 유지", example = "주식왕")
        String nickname,

        @Schema(description = "변경할 캐릭터 ID (0~2). 미전달 시 기존 값 유지", example = "1")
        Long characterId
) {
}
