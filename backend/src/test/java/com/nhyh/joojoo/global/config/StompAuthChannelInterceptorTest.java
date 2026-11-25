package com.nhyh.joojoo.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.nhyh.joojoo.global.auth.StompPrincipal;
import com.nhyh.joojoo.global.auth.TokenValidator;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.security.Principal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;

/**
 * STOMP CONNECT 인증 인터셉터 단위 테스트.
 * 명세: CONNECT 시 "Authorization: Bearer {accessToken}" 헤더를 검증하고,
 * 성공하면 세션 Principal(userId)을 심고, 실패하면 UNAUTHORIZED로 거부한다.
 */
@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    private static final long USER_ID = 42L;

    @Mock
    private ObjectProvider<TokenValidator> tokenValidatorProvider;

    @Mock
    private TokenValidator tokenValidator;

    @Mock
    private MessageChannel channel;

    private StompAuthChannelInterceptor interceptor() {
        return new StompAuthChannelInterceptor(tokenValidatorProvider);
    }

    /** command와 Authorization 헤더를 가진 mutable STOMP 메시지를 만든다. */
    private Message<byte[]> stompMessage(StompCommand command, String authorizationHeader) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setLeaveMutable(true);
        if (authorizationHeader != null) {
            accessor.setNativeHeader("Authorization", authorizationHeader);
        }
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private Principal principalOf(Message<?> message) {
        StompHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        return accessor != null ? accessor.getUser() : null;
    }

    @Nested
    @DisplayName("CONNECT 프레임")
    class Connect {

        @Test
        @DisplayName("유효한 Bearer 토큰이면 userId를 Principal로 설정한다")
        void setsPrincipalWhenTokenValid() {
            when(tokenValidatorProvider.getIfAvailable()).thenReturn(tokenValidator);
            when(tokenValidator.validateAndGetUserId("valid.token")).thenReturn(USER_ID);
            Message<byte[]> message = stompMessage(StompCommand.CONNECT, "Bearer valid.token");

            Message<?> result = interceptor().preSend(message, channel);

            Principal principal = principalOf(result);
            assertThat(principal)
                    .isInstanceOf(StompPrincipal.class)
                    .extracting(Principal::getName)
                    .isEqualTo(String.valueOf(USER_ID));
        }

        @Test
        @DisplayName("Authorization 헤더가 없으면 UNAUTHORIZED")
        void unauthorizedWhenHeaderMissing() {
            Message<byte[]> message = stompMessage(StompCommand.CONNECT, null);

            assertThatThrownBy(() -> interceptor().preSend(message, channel))
                    .isInstanceOfSatisfying(CustomException.class,
                            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

            verifyNoInteractions(tokenValidator);
        }

        @Test
        @DisplayName("Bearer 접두사가 없으면 UNAUTHORIZED")
        void unauthorizedWhenNotBearer() {
            Message<byte[]> message = stompMessage(StompCommand.CONNECT, "valid.token");

            assertThatThrownBy(() -> interceptor().preSend(message, channel))
                    .isInstanceOfSatisfying(CustomException.class,
                            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

            verifyNoInteractions(tokenValidator);
        }

        @Test
        @DisplayName("토큰 검증기가 예외를 던지면 그대로 전파한다(UNAUTHORIZED)")
        void propagatesValidatorException() {
            when(tokenValidatorProvider.getIfAvailable()).thenReturn(tokenValidator);
            when(tokenValidator.validateAndGetUserId("expired.token"))
                    .thenThrow(new CustomException(ErrorCode.UNAUTHORIZED));
            Message<byte[]> message = stompMessage(StompCommand.CONNECT, "Bearer expired.token");

            assertThatThrownBy(() -> interceptor().preSend(message, channel))
                    .isInstanceOfSatisfying(CustomException.class,
                            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        }

        @Test
        @DisplayName("TokenValidator 빈이 없으면 UNAUTHORIZED")
        void unauthorizedWhenValidatorUnavailable() {
            when(tokenValidatorProvider.getIfAvailable()).thenReturn(null);
            Message<byte[]> message = stompMessage(StompCommand.CONNECT, "Bearer valid.token");

            assertThatThrownBy(() -> interceptor().preSend(message, channel))
                    .isInstanceOfSatisfying(CustomException.class,
                            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        }

        @Test
        @DisplayName("Bearer 뒤 토큰이 비어 있으면 UNAUTHORIZED")
        void unauthorizedWhenTokenBlank() {
            Message<byte[]> message = stompMessage(StompCommand.CONNECT, "Bearer ");

            assertThatThrownBy(() -> interceptor().preSend(message, channel))
                    .isInstanceOfSatisfying(CustomException.class,
                            ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

            verifyNoInteractions(tokenValidator);
        }
    }

    @Nested
    @DisplayName("CONNECT 이외 프레임")
    class NonConnect {

        @Test
        @DisplayName("SUBSCRIBE 프레임은 인증하지 않고 그대로 통과시킨다")
        void passesThroughSubscribe() {
            Message<byte[]> message = stompMessage(StompCommand.SUBSCRIBE, null);

            Message<?> result = interceptor().preSend(message, channel);

            assertThat(result).isSameAs(message);
            assertThat(principalOf(result)).isNull();
            verifyNoInteractions(tokenValidatorProvider, tokenValidator);
        }

        @Test
        @DisplayName("SEND 프레임은 Authorization 헤더가 없어도 통과시킨다")
        void passesThroughSend() {
            Message<byte[]> message = stompMessage(StompCommand.SEND, null);

            Message<?> result = interceptor().preSend(message, channel);

            assertThat(result).isSameAs(message);
            verify(tokenValidatorProvider, never()).getIfAvailable();
        }
    }
}
