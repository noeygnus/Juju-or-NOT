package com.nhyh.joojoo.stock.repository;

import com.nhyh.joojoo.stock.entity.StockPrice;
import com.nhyh.joojoo.stock.entity.StockPriceId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface StockPriceRepository extends JpaRepository<StockPrice, StockPriceId> {

    /**
     * 한 종목의 [fromInclusive, toExclusive) 구간 완성 1분봉의 최고가·최저가·누적 거래량을 한 번에 반환한다.
     * 실시간 시세 브로드캐스트가 당일 고가·저가·누적 거래량 집계를 재시작·거래일 시작 시 seed 할 때 쓴다.
     * 봉이 없으면 high/low 는 null, volume 은 0.
     */
    @Query("select max(p.highPrice) as high, min(p.lowPrice) as low, coalesce(sum(p.volume), 0) as volume "
            + "from StockPrice p "
            + "where p.stockId = :stockId and p.minuteAt >= :fromInclusive and p.minuteAt < :toExclusive")
    DailySeed findDailySeed(@Param("stockId") Long stockId,
                           @Param("fromInclusive") Instant fromInclusive,
                           @Param("toExclusive") Instant toExclusive);

    /**
     * 한 종목의 [fromInclusive, toExclusive) 구간 완성 1분봉을 시각 오름차순으로 조회한다.
     * 차트 API가 조회 범위(DAY: 기준 거래일 하루 / WEEK: 최근 7거래일)를 로드할 때 사용한다.
     */
    List<StockPrice> findByStockIdAndMinuteAtGreaterThanEqualAndMinuteAtLessThanOrderByMinuteAtAsc(
            Long stockId, Instant fromInclusive, Instant toExclusive);
    // 등락률 기준가 산출용: 주어진 시각(직전 15분 경계) 이전 가장 최근 1분봉
    Optional<StockPrice> findTopByStockIdAndMinuteAtLessThanOrderByMinuteAtDesc(Long stockId, Instant before);
}
