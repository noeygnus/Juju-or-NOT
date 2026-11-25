package com.nhyh.joojoo.global.auth.jwt;

import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.response.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 인증되지 않은 요청에 대한 진입점.
 * 필터 단계에서 발생하는 인증 실패는 GlobalExceptionHandler 가 처리하지 못하므로,
 * 여기서 공통 ErrorResponse 형식(401 UNAUTHORIZED)으로 직접 응답한다.
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        ErrorResponse body = ErrorResponse.of(ErrorCode.UNAUTHORIZED);
        objectMapper.writeValue(response.getWriter(), body);
    }
}
