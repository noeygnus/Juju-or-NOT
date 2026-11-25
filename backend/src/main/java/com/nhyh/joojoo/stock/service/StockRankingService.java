package com.nhyh.joojoo.stock.service;

import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.dto.StockRankingResponse;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.repository.StockRepository;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 현재 게임 시점 기준 당일 누적 거래량 상위 종목을 조회한다(메인 화면 최초 진입용).
 * 순위는 게임 시세의 당일 누적 거래량 내림차순, 동점은 stockId 오름차순으로 고정한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockRankingService {

    private final ActiveUserGuard activeUserGuard;
    private final StockRepository stockRepository;
    private final GameQuoteService gameQuoteService;
    private final GameClock gameClock;

    /**
     * 거래량 상위 limit개 종목을 반환한다.
     *
     * <p>현재 규모(파일럿, 종목 수십 개)에선 전 종목의 게임 시세를 각각 조회해 앱단에서 정렬한다.
     * 종목 수가 커지면 DB 측 당일 거래량 집계(GROUP BY stock_id)로 상위 N만 뽑도록 개선할 것.
     */
    public StockRankingResponse getRankings(Long userId, int limit) {
        activeUserGuard.requireActive(userId);

        List<Ranked> ranked = stockRepository.findAll().stream()
                .flatMap(stock -> gameQuoteService.currentQuote(stock.getId()).stream()
                        .map(quote -> new Ranked(stock, quote)))
                .sorted(Comparator
                        .comparingLong((Ranked r) -> r.quote().volume()).reversed()
                        .thenComparingLong(r -> r.stock().getId()))
                .limit(limit)
                .toList();

        // 게임 시세가 있는 종목이 하나도 없으면 반환할 시장 데이터가 없다.
        if (ranked.isEmpty()) {
            throw new CustomException(ErrorCode.MARKET_DATA_NOT_FOUND);
        }

        List<StockRankingResponse.Item> items = ranked.stream()
                .map(this::toItem)
                .toList();

        return new StockRankingResponse(asOf(), items);
    }

    private StockRankingResponse.Item toItem(Ranked r) {
        GameQuote quote = r.quote();
        return new StockRankingResponse.Item(
                r.stock().getId(), r.stock().getAliasName(), quote.currentPrice(), quote.changeRate());
    }

    /** 반환 시세의 기준 시각. 장중·폐장 판정은 GameClock.currentMarketTime()에 위임한다(차트·시세 스냅샷과 공용). */
    private OffsetDateTime asOf() {
        return gameClock.currentMarketTime().toOffsetDateTime();
    }

    private record Ranked(Stock stock, GameQuote quote) {
    }
}
