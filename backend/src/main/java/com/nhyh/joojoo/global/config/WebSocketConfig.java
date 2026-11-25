package com.nhyh.joojoo.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * 공통 WebSocket(STOMP) 설정
 * /ws                        → 공통 연결 Endpoint
 *  ├─ /topic/stocks/prices        → 전 종목 실시간 시세 (공유 broadcast, 이벤트당 종목 1개)
 *  ├─ /topic/stocks/rankings      → 거래량 상위 종목 TOP 5 실시간 (공유 broadcast, 매 틱 스냅샷)
 *  ├─ /topic/rankings/return-rate → 수익률 랭킹 전체 보드 실시간 (공유 broadcast, 1분 주기·장중)
 *  ├─ /user/queue/orders          → 내 주문 체결 결과 (개인 큐)
 *  └─ /user/queue/portfolio       → 내 자산 현황 실시간 (개인 큐, 체결·게임보상 시)
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthChannelInterceptor stompAuthChannelInterceptor;
    private final StompErrorHandler stompErrorHandler;

    public WebSocketConfig(StompAuthChannelInterceptor stompAuthChannelInterceptor,
                           StompErrorHandler stompErrorHandler) {
        this.stompAuthChannelInterceptor = stompAuthChannelInterceptor;
        this.stompErrorHandler = stompErrorHandler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns("*");  //배포할 때는 도메인 제한하기(프론트)
        registry.setErrorHandler(stompErrorHandler);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic", "/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(stompAuthChannelInterceptor);
    }
}
