package com.nhyh.joojoo.domain.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 초기 프로필 설정 요청.
 * 형식 검증은 필드별 에러코드를 위해 Service 계층에서 수행한다.
 */
public record ProfileSetupRequest(

        @Schema(description = "서비스에서 사용할 닉네임 (1~20자, 앞뒤 공백 제거 후 검증)", example = "주주")
        String nickname,

        @Schema(description = "사용자가 선택한 캐릭터 ID", example = "1")
        Long characterId
) {
}
