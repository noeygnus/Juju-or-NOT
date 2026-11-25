package com.nhyh.joojoo.domain.news.messaging;

import com.nhyh.joojoo.domain.news.dto.MarketBriefingEvent;
import com.nhyh.joojoo.domain.news.service.NewsBriefingService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.annotation.SubscribeMapping;
import org.springframework.stereotype.Controller;

/**
 * 시장 브리핑 웹소켓(STOMP) 핸들러.
 * 클라이언트가 {@code /topic/news/market-briefing} 을 구독하는 순간, 현재 장 브리핑 스냅샷을
 * 그 구독자에게만 1회 직접 반환한다(브로커 미경유). 이후 갱신은 15분 주기 브로드캐스트로 수신한다.
 * 인증은 CONNECT 단계의 StompAuthChannelInterceptor 가 처리한다.
 */
@Controller
@RequiredArgsConstructor
public class NewsBriefingSocketController {

    private final NewsBriefingService newsBriefingService;

    @SubscribeMapping("/topic/news/market-briefing")
    public MarketBriefingEvent onSubscribe() {
        return newsBriefingService.currentEvent();
    }
}
