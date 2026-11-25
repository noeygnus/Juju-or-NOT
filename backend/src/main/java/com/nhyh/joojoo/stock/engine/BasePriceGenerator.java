package com.nhyh.joojoo.stock.engine;

import org.springframework.stereotype.Component;

/**
 * base(t) = drift + noise 로 게임 시세를 생성한다.
 * drift는 봉의 시가→종가 선형 수렴, noise는 평균회귀(감쇠) 랜덤, 최종가는 [저,고]로 clamp.
 * 순수 로직: prevNoise와 가우시안 표본을 받아 새 노이즈/가격을 돌려주므로 상태는 호출측(엔진)이 보관.
 */
@Component
public class BasePriceGenerator {

    /** 노이즈 크기 = (고-저) × 이 비율. (튜닝값) */
    private static final double SIGMA_RATIO = 0.03;
    /** 매 틱 노이즈 감쇠 계수(0으로 당김). (튜닝값) */
    private static final double DECAY = 0.95;

    /**
     * @param bar       현재 재생 중인 봉(base 입력)
     * @param progress  봉 내 진행도 0~1 (시가→종가 수렴 위치)
     * @param prevNoise 직전 틱 노이즈
     * @param gaussian  N(0,1) 표본 (엔진이 Random.nextGaussian() 주입 — 테스트는 고정값)
     */
    public PriceTick next(Ohlcv bar, double progress, double prevNoise, double gaussian) {
        double sigma = (bar.high() - bar.low()) * SIGMA_RATIO;
        double noise = prevNoise * DECAY + gaussian * sigma;
        double drift = bar.open() + (bar.close() - bar.open()) * progress;
        long price = clamp(Math.round(drift + noise), bar.low(), bar.high());
        return new PriceTick(price, noise);
    }

    private static long clamp(long v, long low, long high) {
        return Math.max(low, Math.min(high, v));
    }
}
