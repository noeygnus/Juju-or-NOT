package com.nhyh.joojoo.stock.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 종목 실시간 시세 이벤트. WebSocket 공유 토픽 {@code /topic/stocks/prices} 로 브로드캐스트된다.
 *
 * <p>시세가 변경된 종목 하나의 최신 값(현재가·등락률·당일 누적 거래량)만 담는다. 종목명·로고 등
 * 변하지 않는 정보는 최초 REST 조회 결과를 쓰므로 여기에 포함하지 않는다. 프론트는 {@code stockId}
 * 로 현재 화면에 있는 종목만 골라 갱신한다.
 */
public record StockPriceEvent(
        long stockId,
        long currentPrice,
        BigDecimal changeRate,   // 직전 15분 경계 종가 대비 등락률(%)
        long volume,             // 현재 게임 시점까지의 당일 누적 거래량
        OffsetDateTime asOf      // 해당 시세 데이터의 기준 시각
) {
}
