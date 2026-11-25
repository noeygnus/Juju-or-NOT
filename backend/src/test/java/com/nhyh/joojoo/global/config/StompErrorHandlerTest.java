package com.nhyh.joojoo.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import tools.jackson.databind.ObjectMapper;

/**
 * STOMP 에러 처리 핸들러 단위 테스트.
 * 명세: 인증 실패 등 예외가 발생하면 ERROR 프레임 본문으로
 * { statusCode, message, error:{ code } } JSON을 내려준다.
 */
class StompErrorHandlerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private StompErrorHandler errorHandler;

    @BeforeEach
    void setUp() {
        errorHandler = new StompErrorHandler(objectMapper);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseBody(Message<byte[]> frame) {
        return objectMapper.readValue(frame.getPayload(), Map.class);
    }

    @Test
    @DisplayName("UNAUTHORIZED 예외 → 401 에러 프레임 (code=UNAUTHORIZED)")
    void unauthorizedFrame() {
        CustomException ex = new CustomException(ErrorCode.UNAUTHORIZED);

        Message<byte[]> frame = errorHandler.handleClientMessageProcessingError(null, ex);

        assertThat(frame).isNotNull();

        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(frame);
        assertThat(accessor.getCommand()).isEqualTo(StompCommand.ERROR);
        assertThat(accessor.getMessage()).isEqualTo(ErrorCode.UNAUTHORIZED.getMessage());

        Map<String, Object> body = parseBody(frame);
        assertThat(body.get("statusCode")).isEqualTo(401);
        assertThat(body.get("message")).isEqualTo("로그인 정보가 유효하지 않습니다.");
        assertThat((Map<String, Object>) body.get("error")).containsEntry("code", "UNAUTHORIZED");
    }

    @Test
    @DisplayName("CustomException이 아닌 예외 → 500 INTERNAL_SERVER_ERROR로 매핑한다")
    void genericExceptionMapsToInternalServerError() {
        Message<byte[]> frame =
                errorHandler.handleClientMessageProcessingError(null, new RuntimeException("boom"));

        Map<String, Object> body = parseBody(frame);
        assertThat(body.get("statusCode")).isEqualTo(500);
        assertThat((Map<String, Object>) body.get("error"))
                .containsEntry("code", "INTERNAL_SERVER_ERROR");
    }

    @Test
    @DisplayName("원인 체인 안쪽에 있는 CustomException까지 찾아 매핑한다")
    void resolvesNestedCustomException() {
        Throwable wrapped =
                new IllegalStateException("wrapper", new CustomException(ErrorCode.UNAUTHORIZED));

        Message<byte[]> frame = errorHandler.handleClientMessageProcessingError(null, wrapped);

        Map<String, Object> body = parseBody(frame);
        assertThat(body.get("statusCode")).isEqualTo(401);
        assertThat((Map<String, Object>) body.get("error")).containsEntry("code", "UNAUTHORIZED");
    }
}
