package com.nhyh.joojoo.order.messaging;

import com.nhyh.joojoo.order.dto.OrderResultEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * 주문 체결 결과를 해당 사용자에게 WebSocket 으로 전송한다.
 *
 * <p>STOMP user destination({@code /user/queue/orders}) 으로 보내며, 라우팅 키는 CONNECT 시
 * {@code StompAuthChannelInterceptor} 가 세션에 심은 principal 이름(= userId 문자열)이다.
 * 따라서 {@code convertAndSendToUser} 의 user 인자도 {@code String.valueOf(userId)} 로 맞춘다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderResultPublisher {

    /** convertAndSendToUser 는 앞에 /user/{userId} 를 붙이므로 여기선 /queue 이하만 지정한다. */
    private static final String USER_DESTINATION = "/queue/orders";

    private final SimpMessagingTemplate messagingTemplate;

    public void publish(Long userId, OrderResultEvent event) {
        messagingTemplate.convertAndSendToUser(String.valueOf(userId), USER_DESTINATION, event);
        log.debug("Order result pushed: userId={}, orderId={}, status={}",
                userId, event.orderId(), event.status());
    }
}
