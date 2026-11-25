package com.nhyh.joojoo.stock.messaging;

import com.nhyh.joojoo.stock.dto.StockDetailPriceEvent;
import com.nhyh.joojoo.stock.dto.StockPriceEvent;
import com.nhyh.joojoo.stock.dto.StockRankingResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * 종목 실시간 시세를 공유 토픽 {@code /topic/stocks/prices} 로 브로드캐스트한다.
 *
 * <p>주문 결과({@code OrderResultPublisher})가 사용자별 개인 큐로 보내는 것과 달리, 시세는 여러
 * 사용자가 동일 이벤트를 수신하는 공유 Topic 이라 {@code convertAndSend}(라우팅 키 없음)를 쓴다.
 * 한 번의 발행은 시세가 변경된 종목 하나의 이벤트를 전달한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockPricePublisher {

    static final String TOPIC = "/topic/stocks/prices";
    static final String RANKINGS_TOPIC = "/topic/stocks/rankings";

    private final SimpMessagingTemplate messagingTemplate;

    public void publish(StockPriceEvent event) {
        messagingTemplate.convertAndSend(TOPIC, event);
        // 매 초 전 종목이 발행되므로 debug 도 과하다. 문제 추적 시에만 trace 로 확인한다.
        if (log.isTraceEnabled()) {
            log.trace("Stock price pushed: stockId={}, price={}, volume={}",
                    event.stockId(), event.currentPrice(), event.volume());
        }
    }

    /** 상세 화면용 시세를 종목별 토픽 {@code /topic/stocks/{stockId}/price} 로 브로드캐스트한다. */
    public void publishDetail(StockDetailPriceEvent event) {
        messagingTemplate.convertAndSend(detailTopic(event.stockId()), event);
        if (log.isTraceEnabled()) {
            log.trace("Stock detail price pushed: stockId={}, price={}, high={}, low={}, volume={}",
                    event.stockId(), event.currentPrice(), event.highPrice(), event.lowPrice(), event.volume());
        }
    }

    /** 종목별 상세 토픽 destination. 예: stockId=1 → {@code /topic/stocks/1/price} */
    static String detailTopic(long stockId) {
        return "/topic/stocks/" + stockId + "/price";
    }

    /** 거래량 상위 종목 TOP N을 공유 토픽 {@code /topic/stocks/rankings} 로 브로드캐스트한다. */
    public void publishRankings(StockRankingResponse rankings) {
        messagingTemplate.convertAndSend(RANKINGS_TOPIC, rankings);
        if (log.isTraceEnabled()) {
            log.trace("Stock rankings pushed: count={}, asOf={}",
                    rankings.stocks().size(), rankings.asOf());
        }
    }
}
