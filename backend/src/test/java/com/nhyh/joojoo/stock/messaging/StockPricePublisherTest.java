package com.nhyh.joojoo.stock.messaging;

import static org.mockito.BDDMockito.then;

import com.nhyh.joojoo.stock.dto.StockDetailPriceEvent;
import com.nhyh.joojoo.stock.dto.StockPriceEvent;
import com.nhyh.joojoo.stock.dto.StockRankingResponse;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class StockPricePublisherTest {

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @InjectMocks
    private StockPricePublisher publisher;

    @Test
    @DisplayName("시세 이벤트를 공유 토픽(/topic/stocks/prices)으로 브로드캐스트한다")
    void 시세_브로드캐스트() {
        StockPriceEvent event = new StockPriceEvent(
                1L, 82_200L, new BigDecimal("1.36"), 15_382_100L,
                OffsetDateTime.parse("2026-09-03T14:32:01+09:00"));

        publisher.publish(event);

        then(messagingTemplate).should().convertAndSend("/topic/stocks/prices", event);
    }

    @Test
    @DisplayName("상세 시세 이벤트를 종목별 토픽(/topic/stocks/{id}/price)으로 전송한다")
    void 상세_시세_브로드캐스트() {
        StockDetailPriceEvent event = new StockDetailPriceEvent(
                7L, 82_200L, 1_100L, new BigDecimal("1.36"), 82_500L, 80_900L, 15_382_100L,
                OffsetDateTime.parse("2026-09-03T14:32:00+09:00"));

        publisher.publishDetail(event);

        then(messagingTemplate).should().convertAndSend("/topic/stocks/7/price", event);
    }

    @Test
    @DisplayName("거래량 TOP N을 공유 토픽(/topic/stocks/rankings)으로 브로드캐스트한다")
    void 거래량_랭킹_브로드캐스트() {
        StockRankingResponse rankings = new StockRankingResponse(
                OffsetDateTime.parse("2026-09-03T14:32:00+09:00"),
                List.of(new StockRankingResponse.Item(1L, "삼성전자", 82_200L, new BigDecimal("1.36"))));

        publisher.publishRankings(rankings);

        then(messagingTemplate).should().convertAndSend("/topic/stocks/rankings", rankings);
    }
}
