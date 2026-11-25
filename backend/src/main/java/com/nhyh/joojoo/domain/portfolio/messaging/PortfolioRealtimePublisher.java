package com.nhyh.joojoo.domain.portfolio.messaging;

import com.nhyh.joojoo.domain.portfolio.dto.AssetSummaryResponse;
import com.nhyh.joojoo.domain.portfolio.service.PortfolioSummaryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * 로그인 사용자의 현재 자산 현황을 개인 전용 destination({@code /user/queue/portfolio})으로 실시간 전송한다.
 *
 * <p>페이로드·계산은 REST 조회({@code GET /api/v1/portfolio/summary})와 동일하게
 * {@link PortfolioSummaryService#getSummary}를 재사용한다. 라우팅 키는 주문 결과 발행과 동일하게
 * CONNECT 시 심긴 principal 이름(= userId 문자열)이며, {@code convertAndSendToUser}가 앞에
 * {@code /user/{userId}}를 붙이므로 여기선 {@code /queue} 이하만 지정한다.
 *
 * <p>발행은 자산을 변경시킨 트리거(체결·게임 보상)의 <b>부가 기능</b>이므로, 실패해도 트리거 로직에
 * 영향을 주지 않도록 예외를 삼키고 로깅만 한다(주문 결과 발행과 동일 원칙).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PortfolioRealtimePublisher {

    private static final String USER_DESTINATION = "/queue/portfolio";

    private final SimpMessagingTemplate messagingTemplate;
    private final PortfolioSummaryService portfolioSummaryService;

    /** 현재 자산 현황을 계산해 해당 사용자에게 전송한다. 자산 변경이 커밋된 이후 호출하는 것을 전제로 한다. */
    public void publish(Long userId) {
        try {
            AssetSummaryResponse summary = portfolioSummaryService.getSummary(userId);
            messagingTemplate.convertAndSendToUser(String.valueOf(userId), USER_DESTINATION, summary);
            log.debug("Portfolio pushed: userId={}, totalAsset={}", userId, summary.totalAsset());
        } catch (Exception e) {
            log.warn("Portfolio push failed (ignored): userId={}", userId, e);
        }
    }
}
