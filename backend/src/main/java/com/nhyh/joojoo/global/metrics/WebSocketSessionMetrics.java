package com.nhyh.joojoo.global.metrics;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.security.Principal;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * 현재 접속 중인 WebSocket(STOMP) 세션 수와 사용자 수를 게이지로 노출한다.
 *
 * <p>카운터(누적)인 다른 지표들과 달리 <b>게이지(현재값)</b>다. "지금 몇 명이 붙어 있나"라서
 * 과거 합계가 의미 없고, 재배포로 프로세스가 바뀌면 자연히 0부터 다시 센다.
 * <ul>
 *   <li>{@code websocket.sessions.active} → {@code websocket_sessions_active}: 연결 수</li>
 *   <li>{@code websocket.users.active} → {@code websocket_users_active}: 고유 사용자 수</li>
 * </ul>
 * 둘을 나눈 이유는 한 사용자가 탭을 여러 개 열면 세션은 여러 개지만 동접자는 1명이기 때문이다.
 * 동접자는 users, 브로드캐스트 부하는 sessions 로 본다.
 *
 * <p>{@link SessionConnectedEvent}는 CONNECT 인증을 통과해 CONNECTED 프레임이 나간 뒤에만 발행된다
 * (거부된 연결은 {@code StompAuthChannelInterceptor}에서 막혀 여기까지 오지 않는다). 따라서 이벤트가
 * 도달한 세션에는 항상 Principal 이 있다. 방어적으로 없으면 집계에서 제외한다.
 *
 * <p>{@link SessionDisconnectEvent}는 한 세션에 두 번 이상 올 수 있어, 제거는 sessionId 기준
 * 멱등 연산({@code remove})으로 처리한다.
 */
@Slf4j
@Component
public class WebSocketSessionMetrics {

    /** sessionId → userId. 연결 중인 세션만 담기며, 크기가 곧 동시 연결 수다. */
    private final Map<String, String> sessionToUser = new ConcurrentHashMap<>();

    public WebSocketSessionMetrics(MeterRegistry registry) {
        Gauge.builder("websocket.sessions.active", sessionToUser, Map::size)
                .description("현재 연결 중인 STOMP 세션 수(한 사용자가 여러 개 가질 수 있음)")
                .register(registry);
        Gauge.builder("websocket.users.active", sessionToUser, WebSocketSessionMetrics::distinctUsers)
                .description("현재 접속 중인 고유 사용자 수(동접자)")
                .register(registry);
    }

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        String sessionId = SimpMessageHeaderAccessor.getSessionId(event.getMessage().getHeaders());
        Principal user = event.getUser();
        if (sessionId == null || user == null) {
            log.warn("WebSocket 세션 집계 제외: sessionId={}, principal 없음={}", sessionId, user == null);
            return;
        }
        sessionToUser.put(sessionId, user.getName());
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        sessionToUser.remove(event.getSessionId());
    }

    /**
     * 중복 세션을 접은 고유 사용자 수. 스크레이프(15초) 때만 호출되고 동접 규모가 수백 명 수준이라
     * 매번 세는 비용이 무시할 만해 캐싱하지 않는다. 규모가 커지면 사용자별 세션 수 맵으로 바꿀 것.
     */
    private static double distinctUsers(Map<String, String> sessions) {
        return new HashSet<>(sessions.values()).size();
    }
}
