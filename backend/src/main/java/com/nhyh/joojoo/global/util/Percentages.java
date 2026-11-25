package com.nhyh.joojoo.global.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 비율(%) 계산 공용 유틸. {@code (numerator / denominator) × 100} 을 소수 2자리로 계산하고,
 * 분모가 0이면 0을 반환한다.
 *
 * <p>등락률·수익률처럼 REST 응답과 WebSocket 이벤트가 <b>같은 값을 보여줘야 하는</b> 계산은
 * 반드시 이 메서드를 공유해, 한쪽만 반올림 방식이 바뀌어 값이 어긋나는 일을 막는다.
 */
public final class Percentages {

    private Percentages() {
    }

    public static BigDecimal percent(long numerator, long denominator) {
        if (denominator == 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_UP);
    }
}
