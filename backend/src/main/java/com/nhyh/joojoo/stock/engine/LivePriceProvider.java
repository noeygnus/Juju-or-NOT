package com.nhyh.joojoo.stock.engine;

import java.util.Optional;

/**
 * 현재 진행 중인(아직 저장 안 된) 1분봉을 조회한다.
 * 시세 엔진이 구현하고, 차트가 마지막(진행 중) 봉을 채울 때 사용한다.
 */
public interface LivePriceProvider {

    /** 종목의 현재 진행 중 1분봉 집계값. 아직 데이터가 없으면 empty. */
    Optional<Ohlcv> currentMinuteBar(long stockId);
}
