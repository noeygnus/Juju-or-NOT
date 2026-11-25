package com.nhyh.joojoo.stock.engine;

import org.springframework.stereotype.Component;

import java.util.Random;

/**
 * 봉의 총거래량을 여러 조각으로 랜덤 분배한다. 합은 항상 total로 보존(마지막 조각이 잔차 흡수).
 * KRX 일봉 거래량을 그 봉의 게임 15분(=15개 1분봉)에 나눠 넣을 때 사용.
 */
@Component
public class VolumeSplitter {

    /** total을 parts개로 나눠 합이 정확히 total인 배열을 만든다. */
    public long[] split(long total, int parts, Random random) {
        if (parts <= 0) {
            return new long[0];
        }
        long[] out = new long[parts];
        double[] weight = new double[parts];
        double weightSum = 0;
        for (int i = 0; i < parts; i++) {
            weight[i] = 0.5 + random.nextDouble(); // 0.5~1.5 (0 방지)
            weightSum += weight[i];
        }
        long assigned = 0;
        for (int i = 0; i < parts - 1; i++) {
            out[i] = Math.round(total * weight[i] / weightSum);
            assigned += out[i];
        }
        out[parts - 1] = total - assigned; // 잔차를 마지막에 몰아 합 보존
        return out;
    }
}
