package com.nhyh.joojoo.global.config;

import com.nhyh.joojoo.global.auth.StompPrincipal;
import com.nhyh.joojoo.global.auth.TokenValidator;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/**
 * STOMP CONNECT 프레임의 Authorization 헤더를 검증하는 인터셉터.
 * 검증 성공 시 세션에 Principal을 설정하고, 실패 시 UNAUTHORIZED로 거부한다.
 */
@Slf4j
@Component
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final ObjectProvider<TokenValidator> tokenValidatorProvider;

    public StompAuthChannelInterceptor(ObjectProvider<TokenValidator> tokenValidatorProvider) {
        this.tokenValidatorProvider = tokenValidatorProvider;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);

        if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
            authenticateConnect(accessor);
        }

        return message;
    }

    /**
     * CONNECT 프레임을 인증한다. 거부 시 사유를 WARN 로그로 남기고 예외를 그대로 던진다(동작 변경 없음).
     *
     * <p>기존엔 거부를 조용히 처리(ERROR 프레임만 전송)해 서버 로그가 없었다. 사용자가 없어도 CONNECT가
     * 대량 거부되며 프론트가 재연결을 반복하는 현상을 진단하기 위해, 거부 사유를 관측 가능하게 남긴다.
     * <ul>
     *   <li>{@code MISSING_OR_MALFORMED_HEADER}: Authorization 헤더 누락/형식오류 (로그인 전 연결 등)</li>
     *   <li>{@code INVALID_OR_EXPIRED_TOKEN}: 토큰은 실렸으나 검증 실패 (만료·무효 등)</li>
     * </ul>
     */
    private void authenticateConnect(StompHeaderAccessor accessor) {
        String authHeader = accessor.getFirstNativeHeader(AUTH_HEADER);
        try {
            String token = resolveToken(authHeader);

            TokenValidator validator = tokenValidatorProvider.getIfAvailable();
            if (validator == null) {
                throw new CustomException(ErrorCode.UNAUTHORIZED);
            }

            Long userId = validator.validateAndGetUserId(token);
            accessor.setUser(new StompPrincipal(String.valueOf(userId)));
        } catch (CustomException e) {
            boolean hasBearer = authHeader != null && authHeader.startsWith(BEARER_PREFIX);
            String reason = hasBearer ? "INVALID_OR_EXPIRED_TOKEN" : "MISSING_OR_MALFORMED_HEADER";
            log.warn("STOMP CONNECT rejected: reason={}, sessionId={}", reason, accessor.getSessionId());
            throw e;
        }
    }

    private String resolveToken(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }
        String token = authorizationHeader.substring(BEARER_PREFIX.length());
        if (token.isBlank()) {
            throw new CustomException(ErrorCode.UNAUTHORIZED);
        }
        return token;
    }
}
