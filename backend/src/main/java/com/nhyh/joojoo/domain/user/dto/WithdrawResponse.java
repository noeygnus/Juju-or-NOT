package com.nhyh.joojoo.domain.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 회원 탈퇴 응답.
 */
public record WithdrawResponse(

        @Schema(description = "탈퇴 처리 후 사용자 상태", example = "WITHDRAWN")
        String status
) {
}
