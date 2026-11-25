package com.nhyh.joojoo.stock.impact;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 가격 임팩트 설정. (application.yaml 의 game.price-impact.* 바인딩)
 *
 * <p>매 틱: {@code impact = impact × decayPerTick + coefficientPerShare × 순매수량}, ±maxRatio 로 제한,
 * {@code 가격 = base × (1 + impact)}. 예) 순매수 20주 → 다음 틱 +1%, 약 35초 뒤 절반, 약 2분 뒤 거의 0.
 *
 * @param coefficientPerShare 순매수 1주당 가격 변화 비율 (0.0005 = 0.05%)
 * @param maxRatio            과거 궤적 대비 최대 이탈 비율 (0.05 = ±5%). 소수 사용자의 가격 조작을 막는다
 * @param decayPerTick        틱마다 곱하는 감쇠 계수. 1 에 가까울수록 오래 남는다 (0.98 → 반감기 약 35틱)
 */
@ConfigurationProperties(prefix = "game.price-impact")
public record PriceImpactProperties(
        double coefficientPerShare,
        double maxRatio,
        double decayPerTick
) {
}
