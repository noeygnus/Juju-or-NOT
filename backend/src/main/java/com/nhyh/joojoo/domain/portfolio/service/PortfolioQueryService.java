package com.nhyh.joojoo.domain.portfolio.service;

import com.nhyh.joojoo.domain.portfolio.dto.HoldingListResponse;
import com.nhyh.joojoo.domain.portfolio.dto.HoldingListResponse.HoldingResponse;
import com.nhyh.joojoo.domain.portfolio.dto.TransactionListResponse;
import com.nhyh.joojoo.domain.portfolio.dto.TransactionListResponse.TransactionResponse;
import com.nhyh.joojoo.domain.portfolio.dto.TransactionType;
import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransaction;
import com.nhyh.joojoo.domain.wallet.repository.MoneyTransactionRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.util.Percentages;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.Trade;
import com.nhyh.joojoo.order.repository.TradeRepository;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보유 자산 조회. 사용자의 보유 종목을 현재 게임 시세로 평가해 종목별 손익을 조립한다.
 *
 * <p>최초 현재가만 이 API로 내려주고, 이후 장중 현재가 변화는 실시간 시세 WebSocket으로 갱신된다.
 * 그래서 평가금액·평가손익·수익률은 프론트가 현재가로 재계산할 수 있도록 원천 값(수량·평단가·현재가)과
 * 함께 내려준다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PortfolioQueryService {

    private final ActiveUserGuard activeUserGuard;
    private final HoldingRepository holdingRepository;
    private final StockRepository stockRepository;
    private final GameQuoteService gameQuoteService;
    private final TradeRepository tradeRepository;
    private final MoneyTransactionRepository moneyTransactionRepository;
    private final GameClock gameClock;

    /**
     * 로그인 사용자의 보유 종목 상세를 평가금액 내림차순으로 조회한다.
     * 보유 수량이 0 이하인 종목은 제외하고, 보유가 없으면 빈 목록을 반환한다.
     */
    public HoldingListResponse getHoldings(Long userId) {
        activeUserGuard.requireActive(userId);

        List<Holding> holdings = holdingRepository.findByUserId(userId).stream()
                .filter(holding -> holding.getQuantity() > 0)
                .toList();
        if (holdings.isEmpty()) {
            return new HoldingListResponse(List.of());
        }

        // 종목 메타(이름·로고)를 보유한 stockId 만큼 한 번에 배치 로드해 N+1 을 피한다.
        Map<Long, Stock> stockById = stockRepository.findAllById(
                        holdings.stream().map(Holding::getStockId).toList()).stream()
                .collect(Collectors.toMap(Stock::getId, stock -> stock));

        return new HoldingListResponse(
                holdings.stream()
                        .map(holding -> toResponse(holding, stockById))
                        .sorted(Comparator.comparingLong(HoldingResponse::evaluationAmount).reversed()
                                .thenComparing(HoldingResponse::stockId))
                        .toList());
    }

    /**
     * 보유 한 건을 현재가로 평가해 응답 행으로 변환한다.
     * 현재가는 매 조회 시점의 게임 시세에서 구하며, 시세가 없으면 자산을 평가할 수 없으므로
     * MARKET_DATA_NOT_FOUND 로 실패시킨다(종목상세 조회와 동일 관례).
     */
    private HoldingResponse toResponse(Holding holding, Map<Long, Stock> stockById) {
        Stock stock = stockById.get(holding.getStockId());
        if (stock == null) {
            // 보유 행이 참조하는 종목이 없으면 데이터 정합성 문제. (매수 체결은 실재 종목에만 일어나므로 정상 경로 아님)
            throw new CustomException(ErrorCode.STOCK_NOT_FOUND);
        }
        long currentPrice = gameQuoteService.currentQuote(holding.getStockId())
                .orElseThrow(() -> new CustomException(ErrorCode.MARKET_DATA_NOT_FOUND))
                .currentPrice();

        long quantity = holding.getQuantity();
        long averagePrice = holding.getAveragePrice();
        long purchaseAmount = quantity * averagePrice;
        long evaluationAmount = quantity * currentPrice;
        long evaluationPnl = evaluationAmount - purchaseAmount;
        BigDecimal evaluationReturnRate = Percentages.percent(evaluationPnl, purchaseAmount);

        return new HoldingResponse(
                stock.getId(),
                stock.getAliasName(),
                stock.getLogoUrl(),
                quantity,
                evaluationPnl,
                evaluationAmount,
                currentPrice,
                evaluationReturnRate,
                purchaseAmount,
                averagePrice);
    }

    /**
     * 로그인 사용자의 자산 거래 내역을 조회한다. 주식 체결(BUY/SELL)과 게임 보상(GAME_REWARD)을
     * 하나의 목록으로 합쳐 발생 시각 내림차순으로 페이징한다.
     * date 가 있으면 해당 게임 거래일의 내역만, 없으면 전체 기간을 조회한다.
     *
     * <p>서로 다른 두 테이블을 합치므로 단일 JPA Page 로는 총건수를 낼 수 없어, 앱에서 병합·정렬 후
     * 수동으로 페이징한다. (게임 특성상 유저당 건수가 제한적이라 파일럿 범위에서 채택한 방식)
     */
    public TransactionListResponse getTransactions(Long userId, LocalDate date, int page, int size) {
        activeUserGuard.requireActive(userId);

        ZoneId zone = gameClock.now().getZone();

        // date 가 없으면 전체 기간, 있으면 게임 거래일 구간으로 조회한다. 전체 기간을 하나의 조건부
        // 쿼리(:from is null ...)로 처리하면 null Instant 의 타입을 PostgreSQL 이 추론하지 못해 실패하므로,
        // 전체/구간 쿼리를 메서드로 분리해 호출한다.
        List<Trade> trades;
        List<MoneyTransaction> rewards;
        if (date == null) {
            trades = tradeRepository.findByUserId(userId);
            rewards = moneyTransactionRepository.findUserGameRewards(userId);
        } else {
            // 게임 거래일 D 의 실제 시각 구간 = [D 09:00, D+1 09:00). GameClock 이 "09:00 이전은 전날"로
            // 거래일을 정의하므로 경계는 18:00 이 아니라 다음날 개장 시각이다.
            Instant from = ZonedDateTime.of(date, GameClock.OPEN, zone).toInstant();
            Instant toExclusive = ZonedDateTime.of(date.plusDays(1), GameClock.OPEN, zone).toInstant();
            trades = tradeRepository.findUserTradesBetween(userId, from, toExclusive);
            rewards = moneyTransactionRepository.findUserGameRewardsBetween(userId, from, toExclusive);
        }

        // 체결 종목명은 배치로 한 번에 로드해 N+1 을 피한다. (보상은 종목이 없다)
        Map<Long, String> stockNameById = stockRepository.findAllById(
                        trades.stream().map(Trade::getStockId).distinct().toList()).stream()
                .collect(Collectors.toMap(Stock::getId, Stock::getAliasName));

        // 두 소스를 (정렬키=발생 Instant, 응답 행)으로 합친다.
        List<Row> rows = new ArrayList<>(trades.size() + rewards.size());
        trades.forEach(trade -> rows.add(toTradeRow(trade, stockNameById, zone)));
        rewards.forEach(reward -> rows.add(toRewardRow(reward, zone)));

        // 발생 시각 내림차순. 동시각이면 transactionId 내림차순으로 페이지 경계가 흔들리지 않게 결정적 정렬.
        rows.sort(Comparator.comparing(Row::occurredAt)
                .thenComparing(row -> row.response().transactionId())
                .reversed());

        long totalElements = rows.size();
        int totalPages = (int) Math.ceil((double) totalElements / size);

        List<TransactionResponse> content = rows.stream()
                .skip((long) page * size)
                .limit(size)
                .map(Row::response)
                .toList();

        return new TransactionListResponse(content, page, size, totalPages, totalElements);
    }

    /** 체결 한 건을 응답 행으로. 체결금액 = 체결가 × 수량, rewardAmount 는 null. */
    private Row toTradeRow(Trade trade, Map<Long, String> stockNameById, ZoneId zone) {
        TransactionType type = trade.getSide() == OrderSide.BUY ? TransactionType.BUY : TransactionType.SELL;
        long transactionAmount = trade.getPrice() * trade.getQuantity();
        TransactionResponse response = new TransactionResponse(
                "TRADE-" + trade.getId(),
                type,
                trade.getTradedAt().atZone(zone).toOffsetDateTime(),
                trade.getStockId(),
                stockNameById.get(trade.getStockId()),
                trade.getPrice(),
                trade.getQuantity(),
                transactionAmount,
                null);
        return new Row(trade.getTradedAt(), response);
    }

    /** 게임 보상 한 건을 응답 행으로. 주식 거래 필드는 전부 null, rewardAmount 만 채운다. */
    private Row toRewardRow(MoneyTransaction reward, ZoneId zone) {
        TransactionResponse response = new TransactionResponse(
                "REWARD-" + reward.getId(),
                TransactionType.GAME_REWARD,
                reward.getTransactedAt().atZone(zone).toOffsetDateTime(),
                null, null, null, null, null,
                reward.getChangeAmount());
        return new Row(reward.getTransactedAt(), response);
    }

    /** 병합·정렬용 중간 표현. 정렬키(발생 Instant)를 응답 행과 함께 들고 다닌다. */
    private record Row(Instant occurredAt, TransactionResponse response) {
    }
}
