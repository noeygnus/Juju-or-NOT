package com.nhyh.joojoo.stock.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * 종목 상세 화면용 실시간 시세 이벤트. 종목별 토픽 {@code /topic/stocks/{stockId}/price} 로 전달된다.
 *
 * <p>목록용 {@link StockPriceEvent} 보다 상세 화면에 필요한 값(기준가 대비 변동금액, 당일 고가·저가)을
 * 더 담는다. 시가(openPrice)는 장중 불변이라 최초 상세 REST 조회 결과를 쓰므로 포함하지 않는다.
 */
public record StockDetailPriceEvent(
        long stockId,
        long currentPrice,
        long changeAmount,       // 직전 15분 경계 종가 대비 변동 금액
        BigDecimal changeRate,   // 직전 15분 경계 종가 대비 등락률(%)
        long highPrice,          // 당일 현재까지의 최고가
        long lowPrice,           // 당일 현재까지의 최저가
        long volume,             // 당일 현재까지의 누적 거래량
        OffsetDateTime asOf      // 해당 시세의 기준 시각
) {
}
