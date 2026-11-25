package com.nhyh.joojoo.stock.repository;

import com.nhyh.joojoo.stock.entity.DailyPrice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface DailyPriceRepository extends JpaRepository<DailyPrice, Long> {

    boolean existsByStock_IdAndTradeDate(Long stockId, LocalDate tradeDate);
    // 최신순 2개 (현재가 = [0], 전일 종가 = [1])
    List<DailyPrice> findTop2ByStock_IdOrderByTradeDateDesc(Long stockId);

    // 종목별·거래일 오름차순 전량 (엔진이 base 리플레이용으로 인메모리 로드)
    List<DailyPrice> findAllByOrderByStock_IdAscTradeDateAsc();

    // base 원천 존재 여부 (차트: 빈결과 vs MARKET_DATA_NOT_FOUND 판정)
    boolean existsByStock_Id(Long stockId);
}
