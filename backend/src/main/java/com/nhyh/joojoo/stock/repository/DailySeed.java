package com.nhyh.joojoo.stock.repository;

/**
 * 실시간 시세 브로드캐스트가 거래일 시작·재시작 시 in-memory 집계를 한 번에 seed 하기 위한 조회 결과.
 * 당일 저장된 1분봉들의 최고가·최저가·누적 거래량이며, 봉이 하나도 없으면 high/low 는 null, volume 은 0.
 */
public interface DailySeed {
    Long getHigh();
    Long getLow();
    long getVolume();
}
