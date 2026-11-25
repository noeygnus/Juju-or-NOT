package com.nhyh.joojoo.domain.news.messaging;

import com.nhyh.joojoo.domain.news.dto.MarketBriefingEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * 시장 브리핑을 공유 토픽 {@code /topic/news/market-briefing} 으로 브로드캐스트한다.
 * 여러 사용자가 동일 이벤트를 수신하는 공유 Topic 이라 {@code convertAndSend}(라우팅 키 없음)를 쓴다.
 * (종목 시세 {@link com.nhyh.joojoo.stock.messaging.StockPricePublisher} 와 동일 패턴)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NewsBriefingPublisher {

    static final String TOPIC = "/topic/news/market-briefing";

    private final SimpMessagingTemplate messagingTemplate;

    /** 현재 장 브리핑 이벤트를 전체 구독자에게 발행한다. */
    public void publish(MarketBriefingEvent event) {
        messagingTemplate.convertAndSend(TOPIC, event);
        if (log.isDebugEnabled()) {
            log.debug("Market briefing pushed: type={}, data={}", event.type(), event.data());
        }
    }
}
