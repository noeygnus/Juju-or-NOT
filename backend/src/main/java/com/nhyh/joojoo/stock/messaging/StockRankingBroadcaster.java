package com.nhyh.joojoo.stock.messaging;

import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.dto.StockPriceEvent;
import com.nhyh.joojoo.stock.dto.StockRankingResponse;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.repository.StockRepository;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 현재 게임 시점의 당일 누적 거래량 상위 종목(TOP N)을 공유 토픽 {@code /topic/stocks/rankings} 로 브로드캐스트한다.
 *
 * <p>순위 산출은 {@link StockPriceBroadcaster}가 매 틱 유지하는 종목별 최신 시세 스냅샷(현재가·등락률·당일
 * 누적 거래량)을 그대로 재사용한다. DB·Kafka 재조회 없이 in-memory 상태만으로 계산하므로 초당 발행에 적합하다.
 * 정렬은 REST 조회 API(거래량 랭킹)와 동일하게 거래량 내림차순, 동점은 stockId 오름차순으로 고정한다.
 *
 * <p>엔진 스케줄러(단일 스레드)에서 한 틱의 전 종목 broadcast 직후에만 호출하는 것을 전제로 한다.
 */
@Component
@RequiredArgsConstructor
public class StockRankingBroadcaster {

    private final StockPriceBroadcaster priceBroadcaster;
    private final StockPricePublisher publisher;
    private final StockRepository stockRepository;
    private final GameClock gameClock;

    // 종목명은 불변이라 최초 1회만 로드해 캐시한다(엔진 단일 스레드 접근).
    private Map<Long, String> nameCache;

    /**
     * 최신 스냅샷에서 거래량 상위 limit개를 골라 {@code /topic/stocks/rankings} 로 발행한다.
     * 아직 시세가 하나도 없으면(개장 직후 첫 틱 이전 등) 보낼 데이터가 없으므로 발행하지 않는다.
     */
    public void broadcast(int limit) {
        List<StockPriceEvent> snapshot = priceBroadcaster.latestSnapshot();
        if (snapshot.isEmpty()) {
            return;
        }

        List<StockRankingResponse.Item> items = snapshot.stream()
                .sorted(Comparator
                        .comparingLong(StockPriceEvent::volume).reversed()
                        .thenComparingLong(StockPriceEvent::stockId))
                .limit(limit)
                .map(e -> new StockRankingResponse.Item(
                        e.stockId(), nameOf(e.stockId()), e.currentPrice(), e.changeRate()))
                .toList();

        // asOf는 실시간 스트림이라 현재 게임 시각(초 단위)을 쓴다. REST 랭킹 조회(GameClock.currentMarketTime,
        // 장중 분 시작·폐장 시 18:00)와 달리 초 단위로 갱신되는 점은 의도된 차이다.
        publisher.publishRankings(new StockRankingResponse(gameClock.now().toOffsetDateTime(), items));
    }

    private String nameOf(long stockId) {
        if (nameCache == null) {
            Map<Long, String> cache = new HashMap<>();
            for (Stock stock : stockRepository.findAll()) {
                cache.put(stock.getId(), stock.getAliasName());
            }
            nameCache = cache;
        }
        return nameCache.get(stockId);
    }
}
