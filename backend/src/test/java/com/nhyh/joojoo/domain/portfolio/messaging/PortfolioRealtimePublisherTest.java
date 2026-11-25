package com.nhyh.joojoo.domain.portfolio.messaging;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.portfolio.dto.AssetSummaryResponse;
import com.nhyh.joojoo.domain.portfolio.service.PortfolioSummaryService;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class PortfolioRealtimePublisherTest {

    @Mock
    SimpMessagingTemplate messagingTemplate;
    @Mock
    PortfolioSummaryService portfolioSummaryService;

    @InjectMocks
    PortfolioRealtimePublisher portfolioRealtimePublisher;

    @Test
    @DisplayName("현재 자산 현황을 계산해 개인 destination(/queue/portfolio)으로 userId 라우팅해 전송한다")
    void publish_sendsSummaryToUserQueue() {
        AssetSummaryResponse summary = new AssetSummaryResponse(
                12_345_678L, 234_567L, new BigDecimal("2.46"), 3_200_000L,
                1_045_678L, new BigDecimal("9.24"));
        given(portfolioSummaryService.getSummary(7L)).willReturn(summary);

        portfolioRealtimePublisher.publish(7L);

        then(messagingTemplate).should().convertAndSendToUser("7", "/queue/portfolio", summary);
    }

    @Test
    @DisplayName("자산 계산이 실패해도 예외를 전파하지 않고(트리거 격리) 전송하지 않는다")
    void publish_isolatesFailure() {
        given(portfolioSummaryService.getSummary(7L)).willThrow(new RuntimeException("boom"));

        assertThatCode(() -> portfolioRealtimePublisher.publish(7L)).doesNotThrowAnyException();

        then(messagingTemplate).should(never()).convertAndSendToUser(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.<Object>any());
    }
}
