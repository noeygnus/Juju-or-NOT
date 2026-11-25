package com.nhyh.joojoo.global.config;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.StompWebSocketEndpointRegistration;

/**
 * WebSocketConfig 배선(wiring) 단위 테스트.
 * 명세의 destination 구조(/ws, /topic, /queue, /user)와 인증/에러 처리기가
 * 올바르게 등록되는지 검증한다. (설정이 조용히 깨지는 것을 막는 안전망)
 */
@ExtendWith(MockitoExtension.class)
class WebSocketConfigTest {

    @Mock
    private StompAuthChannelInterceptor stompAuthChannelInterceptor;

    @Mock
    private StompErrorHandler stompErrorHandler;

    private WebSocketConfig config() {
        return new WebSocketConfig(stompAuthChannelInterceptor, stompErrorHandler);
    }

    @Test
    @DisplayName("/ws 엔드포인트를 등록하고 커스텀 에러 핸들러를 연결한다")
    void registersEndpointAndErrorHandler() {
        StompEndpointRegistry registry = mock(StompEndpointRegistry.class);
        StompWebSocketEndpointRegistration registration =
                mock(StompWebSocketEndpointRegistration.class);
        when(registry.addEndpoint("/ws")).thenReturn(registration);

        config().registerStompEndpoints(registry);

        verify(registry).addEndpoint("/ws");
        verify(registration).setAllowedOriginPatterns("*");
        verify(registry).setErrorHandler(stompErrorHandler);
    }

    @Test
    @DisplayName("브로커(/topic,/queue)와 destination prefix(/app,/user)를 설정한다")
    void configuresBrokerAndPrefixes() {
        MessageBrokerRegistry registry = mock(MessageBrokerRegistry.class);

        config().configureMessageBroker(registry);

        verify(registry).enableSimpleBroker("/topic", "/queue");
        verify(registry).setApplicationDestinationPrefixes("/app");
        verify(registry).setUserDestinationPrefix("/user");
    }

    @Test
    @DisplayName("클라이언트 인바운드 채널에 인증 인터셉터를 등록한다")
    void registersAuthInterceptor() {
        ChannelRegistration registration = mock(ChannelRegistration.class);

        config().configureClientInboundChannel(registration);

        verify(registration).interceptors(stompAuthChannelInterceptor);
    }
}
