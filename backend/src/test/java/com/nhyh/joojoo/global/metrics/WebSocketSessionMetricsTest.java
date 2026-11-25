package com.nhyh.joojoo.global.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.nhyh.joojoo.global.auth.StompPrincipal;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.security.Principal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * 동접 게이지 단위 테스트.
 *
 * <p>검증 대상은 "연결/종료 이벤트가 두 게이지를 어떻게 움직이는가"다. 특히 <b>세션 수와 동접자 수가
 * 갈리는 지점</b>(한 사용자의 멀티 탭)과, Spring 이 중복 발행할 수 있는 종료 이벤트의 멱등성을 본다.
 * 실제 {@link SimpleMeterRegistry}에 등록해 게이지 값을 직접 읽는다.
 */
class WebSocketSessionMetricsTest {

    private MeterRegistry registry;
    private WebSocketSessionMetrics metrics;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        metrics = new WebSocketSessionMetrics(registry);
    }

    private double sessions() {
        return registry.get("websocket.sessions.active").gauge().value();
    }

    private double users() {
        return registry.get("websocket.users.active").gauge().value();
    }

    private void connect(String sessionId, String userId) {
        Principal user = userId == null ? null : new StompPrincipal(userId);
        metrics.onConnected(new SessionConnectedEvent(this, message(sessionId, user), user));
    }

    private void disconnect(String sessionId) {
        metrics.onDisconnect(new SessionDisconnectEvent(this, message(sessionId, null), sessionId, CloseStatus.NORMAL));
    }

    private Message<byte[]> message(String sessionId, Principal user) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECTED);
        accessor.setSessionId(sessionId);
        accessor.setUser(user);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    @DisplayName("연결 전에는 두 게이지 모두 0이다")
    void zeroBeforeAnyConnection() {
        assertThat(sessions()).isZero();
        assertThat(users()).isZero();
    }

    @Test
    @DisplayName("연결되면 세션 수와 동접자 수가 함께 는다")
    void connectionIncrementsBothGauges() {
        connect("s1", "1");
        connect("s2", "2");

        assertThat(sessions()).isEqualTo(2);
        assertThat(users()).isEqualTo(2);
    }

    @Test
    @DisplayName("한 사용자가 탭을 두 개 열면 세션은 2, 동접자는 1이다")
    void multipleSessionsOfSameUserCountAsOneUser() {
        connect("s1", "1");
        connect("s2", "1");

        assertThat(sessions()).isEqualTo(2);
        assertThat(users()).isEqualTo(1);
    }

    @Test
    @DisplayName("멀티 탭 중 하나만 닫히면 세션만 줄고 동접자는 유지된다")
    void closingOneTabKeepsUserCounted() {
        connect("s1", "1");
        connect("s2", "1");

        disconnect("s1");

        assertThat(sessions()).isEqualTo(1);
        assertThat(users()).isEqualTo(1);
    }

    @Test
    @DisplayName("마지막 세션이 닫히면 동접자에서도 빠진다")
    void closingLastSessionRemovesUser() {
        connect("s1", "1");

        disconnect("s1");

        assertThat(sessions()).isZero();
        assertThat(users()).isZero();
    }

    @Test
    @DisplayName("같은 세션의 종료 이벤트가 두 번 와도 한 번만 줄어든다")
    void duplicateDisconnectIsIdempotent() {
        connect("s1", "1");
        connect("s2", "2");

        disconnect("s1");
        disconnect("s1");

        assertThat(sessions()).isEqualTo(1);
        assertThat(users()).isEqualTo(1);
    }

    @Test
    @DisplayName("Principal 없는 연결은 집계하지 않는다")
    void connectionWithoutPrincipalIsIgnored() {
        connect("s1", null);

        assertThat(sessions()).isZero();
        assertThat(users()).isZero();
    }

    @Test
    @DisplayName("스프링 컨텍스트에 올리면 STOMP 연결/종료 이벤트가 리스너까지 전달된다")
    void listenersAreWiredToApplicationEvents() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.registerBean(MeterRegistry.class, SimpleMeterRegistry::new);
            context.register(WebSocketSessionMetrics.class);
            context.refresh();
            MeterRegistry contextRegistry = context.getBean(MeterRegistry.class);
            Principal user = new StompPrincipal("1");

            context.publishEvent(new SessionConnectedEvent(this, message("s1", user), user));
            assertThat(contextRegistry.get("websocket.users.active").gauge().value()).isEqualTo(1);

            context.publishEvent(
                    new SessionDisconnectEvent(this, message("s1", null), "s1", CloseStatus.NORMAL));
            assertThat(contextRegistry.get("websocket.users.active").gauge().value()).isZero();
        }
    }
}
