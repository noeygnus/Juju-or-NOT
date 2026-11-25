package com.nhyh.joojoo.stock.impact;

/**
 * 가격 임팩트 공식. 상태 없는 순수 계산이라 입력만으로 결과가 정해진다(단위 테스트 용이).
 */
final class PriceImpactCalculator {

    private PriceImpactCalculator() {
    }

    /**
     * 직전 임팩트를 감쇠시키고 이번 틱 순매수량만큼 더한 뒤 ±maxRatio 로 자른다.
     *
     * @param netFlow 이번 틱 순매수량(매수 수량 합 − 매도 수량 합). 음수면 가격을 끌어내린다
     */
    static double nextImpact(double prevImpact, long netFlow, PriceImpactProperties props) {
        double next = prevImpact * props.decayPerTick() + props.coefficientPerShare() * netFlow;
        return Math.max(-props.maxRatio(), Math.min(props.maxRatio(), next));
    }

    /** base 가격에 임팩트를 곱해 최종 가격을 낸다. 최소 1원을 보장한다(가격 0 이하 방지). */
    static long apply(long basePrice, double impact) {
        return Math.max(1L, Math.round(basePrice * (1 + impact)));
    }
}
