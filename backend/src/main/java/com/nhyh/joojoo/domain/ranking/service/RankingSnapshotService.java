package com.nhyh.joojoo.domain.ranking.service;

import com.nhyh.joojoo.domain.ranking.entity.PortfolioDailySnapshot;
import com.nhyh.joojoo.domain.ranking.repository.PortfolioDailySnapshotRepository;
import com.nhyh.joojoo.domain.ranking.writer.RankingEntry;
import com.nhyh.joojoo.domain.ranking.writer.RankingRedisWriter;
import com.nhyh.joojoo.domain.ranking.writer.RankingSnapshotWriter;
import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransactionType;
import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.MoneyTransactionRepository;
import com.nhyh.joojoo.domain.wallet.repository.UserRewardSum;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.repository.TradeRepository;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.entity.Stock;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import com.nhyh.joojoo.stock.service.GameQuote;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Session;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 전 활성 유저의 투자 성과를 계산해 일별 성과 스냅샷과 랭킹 스냅샷을 갱신한다. (스케줄러가 15분 주기로 호출, ranking.snapshot.cron)
 *
 * <p>손익금(profit) = 총자산 − 총 코인 유입액. 현금이 게임 보상으로만 유입되므로 원금을 넘은 부분은 곧 주식 손익이다.
 * <p>수익률(returnRate) = 누적 손익 ÷ 원금(누적 유입액). 손익금과 같은 두 값으로 만든 단순 비율이라 부호가
 * 항상 일치한다(손익금 양수면 수익률도 양수). 유저가 "받은 코인 대비 얼마 벌었나"로 바로 검산할 수 있다.
 *
 * <p>확장 여지: "게임으로 번 코인 순위"(누적 코인 유입액 = injectedAllTime 기준)도 같은 데이터로 낼 수 있으나 이번 범위 제외.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RankingSnapshotService {

    /**
     * 스냅샷 갱신 트랜잭션 안에서만 쓰는 JDBC 배치 크기. 유저당 일별 스냅샷·랭킹 행을 1건씩 INSERT/UPDATE 하므로
     * 묶어서 보내 왕복을 줄인다. 전역(hibernate.jdbc.batch_size)이 아니라 이 세션에만 적용해, 즉시 flush 로
     * 제약 위반을 잡는 주문 경로 등 다른 트랜잭션의 동작은 바꾸지 않는다.
     */
    private static final int SNAPSHOT_JDBC_BATCH_SIZE = 100;

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final HoldingRepository holdingRepository;
    private final MoneyTransactionRepository moneyTransactionRepository;
    private final PortfolioDailySnapshotRepository portfolioRepository;
    private final StockRepository stockRepository;
    private final GameQuoteService gameQuoteService;
    private final GameClock gameClock;
    private final RankingSnapshotWriter rankingSnapshotWriter;
    private final RankingRedisWriter rankingRedisWriter;
    /** EngineLeadership 은 game.engine.enabled=true 일 때만 존재하므로 lazy 조회한다(엔진 비활성 환경 대비). */
    private final ObjectProvider<EngineLeadership> engineLeadership;
    private final UserPerformanceCalculator userPerformanceCalculator;
    private final TradeRepository tradeRepository;
    private final EntityManager entityManager;

    /** 오늘(현재 거래일) 기준으로 전 유저의 성과·랭킹 스냅샷을 재계산한다. */
    @Transactional
    public void refresh() {
        entityManager.unwrap(Session.class).setJdbcBatchSize(SNAPSHOT_JDBC_BATCH_SIZE);
        LocalDate tradingDay = gameClock.currentTradingDay();

        BatchContext ctx = loadBatchContext();
        List<User> users = userRepository.findByStatus(UserStatus.ACTIVE);
        List<Perf> perfs = new ArrayList<>(users.size());

        // 일별 성과 계산에 필요한 값(직전 스냅샷·그 이후 유입액·오늘 행)을 유저별로 조회하지 않고 한 번씩 일괄 조회한다.
        // 유저마다 조회하면(N+1) 쿼리 수뿐 아니라, 트랜잭션 안에 쌓인 영속 엔티티 전체를 매 쿼리 직전 자동 flush 가
        // 변경 감지해 비용이 유저 수의 제곱으로 늘어난다(1,000명 × 이력 30일에서 약 46초 측정).
        Map<Long, PortfolioDailySnapshot> prevByUser = byUserId(portfolioRepository.findLatestBefore(tradingDay));
        Map<Long, Long> inflowSincePrev = toAmountMap(moneyTransactionRepository.sumSinceLatestSnapshotBefore(
                MoneyTransactionType.GAME_REWARD, tradingDay));
        Map<Long, PortfolioDailySnapshot> todayByUser = byUserId(portfolioRepository.findBySnapshotDate(tradingDay));
        List<PortfolioDailySnapshot> newTodaySnapshots = new ArrayList<>();

        for (User user : users) {
            Long userId = user.getId();

            long totalAsset = totalAsset(
                    ctx.balanceByUser().getOrDefault(userId, 0L),
                    ctx.holdingsByUser().getOrDefault(userId, List.of()),
                    ctx.priceByStock());
            long injected = ctx.injectedAllTime().getOrDefault(userId, 0L);

            UserPerformance performance = userPerformanceCalculator.computeFromPrevious(
                    totalAsset, injected, prevByUser.get(userId), inflowSincePrev.getOrDefault(userId, 0L));

            // 개인 일별 성과 스냅샷은 매매 여부와 무관하게 항상 남긴다(본인 프로필·성과 이력 유지).
            // 이미 있으면 영속 상태에서 변경 감지로 갱신하고, 없으면 모아서 한 번에 저장한다.
            PortfolioDailySnapshot today = todayByUser.get(userId);
            if (today != null) {
                today.update(performance.totalAsset(), performance.dailyPnl(), performance.dailyReturnRate());
            } else {
                newTodaySnapshots.add(PortfolioDailySnapshot.of(tradingDay, userId,
                        performance.totalAsset(), performance.dailyPnl(), performance.dailyReturnRate()));
            }

            // 랭킹 게시판에는 실제 매매한 유저만 올린다.
            if (ctx.tradedUserIds().contains(userId)) {
                perfs.add(new Perf(userId, performance.totalPnl(), performance.totalReturnRate()));
            }
        }
        portfolioRepository.saveAll(newTodaySnapshots);

        List<RankingEntry> ranked = rankAndBuild(perfs);
        rankingSnapshotWriter.writeAll(tradingDay, ranked);   // RDB: 원본(모든 인스턴스가 기록, 멱등 upsert)

        // Redis 적재는 읽기 전용 투영이라 리더 1대만 수행한다(다중 인스턴스 중복 재적재·경합 방지).
        if (isLeader()) {
            rankingRedisWriter.writeAll(tradingDay, ranked);
        }
    }

    /** 시세 발행 리더인지. EngineLeadership 은 엔진 활성 시에만 존재하므로 없으면 리더 아님으로 본다. */
    private boolean isLeader() {
        EngineLeadership leadership = engineLeadership.getIfAvailable();
        return leadership != null && leadership.isLeader();
    }

    /**
     * 현재가 기준 수익률 랭킹 보드를 <b>부수효과 없이</b> 계산한다(1분 주기 실시간 broadcast용).
     * 순위 내림차순(수익률 1위 먼저)으로 정렬된 전체 보드를 돌려주며, DB 쓰기(일별 스냅샷·랭킹 스냅샷)는 하지 않는다.
     *
     * <p>누적 손익·수익률은 현재 총자산과 누적 유입액만으로 산출되므로({@link UserPerformanceCalculator#computeCumulative})
     * 유저별 일별 이력을 로드하지 않아(N+1 없음) 매분 호출에 적합하다. refresh()와 동일한 배치 조회·랭킹 규칙을
     * 공유하고, 실거래 유저만 포함하는 점(코인만 받고 거래 안 한 유저 제외)도 동일하다.
     */
    @Transactional(readOnly = true)
    public List<RankingBoardRow> computeReturnRateBoard() {
        BatchContext ctx = loadBatchContext();
        List<User> users = userRepository.findByStatus(UserStatus.ACTIVE);

        Map<Long, User> userById = new HashMap<>();
        List<Perf> perfs = new ArrayList<>(users.size());
        for (User user : users) {
            Long userId = user.getId();
            if (!ctx.tradedUserIds().contains(userId)) {
                continue;   // 실거래 없는 유저는 랭킹 대상이 아니다.
            }
            long totalAsset = totalAsset(
                    ctx.balanceByUser().getOrDefault(userId, 0L),
                    ctx.holdingsByUser().getOrDefault(userId, List.of()),
                    ctx.priceByStock());
            long injected = ctx.injectedAllTime().getOrDefault(userId, 0L);

            UserPerformanceCalculator.CumulativePerformance cumulative =
                    userPerformanceCalculator.computeCumulative(totalAsset, injected);
            perfs.add(new Perf(userId, cumulative.totalPnl(), cumulative.returnRate()));
            userById.put(userId, user);
        }

        // profit·returnRate 순위는 refresh()와 동일 규칙으로 매기고, 응답은 수익률 순위 오름차순으로 정렬해 바로 렌더 가능하게 한다.
        return rankAndBuild(perfs).stream()
                .sorted(Comparator.comparingInt(RankingEntry::returnRateRank))
                .map(e -> {
                    User u = userById.get(e.userId());
                    return new RankingBoardRow(u.getCharacterId(), u.getNickname(),
                            e.profit(), e.returnRate(), e.profitRank(), e.returnRateRank());
                })
                .toList();
    }

    /** refresh()와 실시간 보드 계산이 공유하는 배치 조회. 유저 순회에서 재사용할 값을 한 번씩만 조회한다(N+1 회피). */
    private BatchContext loadBatchContext() {
        Map<Long, Long> priceByStock = currentPriceByStock();
        Map<Long, Long> injectedAllTime = toAmountMap(
                moneyTransactionRepository.sumByUser(MoneyTransactionType.GAME_REWARD));
        Map<Long, Long> balanceByUser = walletRepository.findAll().stream()
                .collect(Collectors.toMap(Wallet::getUserId, Wallet::getBalance));
        Map<Long, List<Holding>> holdingsByUser = holdingRepository.findAll().stream()
                .collect(Collectors.groupingBy(Holding::getUserId));
        // 실제 매매(체결) 이력이 있는 유저만 랭킹에 올린다. 코인만 받고 거래를 안 한 유저(손익 0원)는 제외.
        Set<Long> tradedUserIds = Set.copyOf(tradeRepository.findDistinctUserIds());
        return new BatchContext(priceByStock, injectedAllTime, balanceByUser, holdingsByUser, tradedUserIds);
    }

    /**
     * 종목당 현재가를 한 번씩만 계산해 맵으로 캐싱한다(유저마다 재계산하지 않기 위함).
     * 시세를 못 구한 종목은 맵에 넣지 않고(→ 평가 시 평단가로 대체) 목록을 경고 로그로 남겨,
     * 자산이 조용히 0으로 사라지지 않게 한다.
     */
    private Map<Long, Long> currentPriceByStock() {
        Map<Long, Long> priceByStock = new HashMap<>();
        List<Long> missing = new ArrayList<>();
        for (Stock stock : stockRepository.findAll()) {
            gameQuoteService.currentQuote(stock.getId())
                    .ifPresentOrElse(
                            quote -> priceByStock.put(stock.getId(), quote.currentPrice()),
                            () -> missing.add(stock.getId()));
        }
        if (!missing.isEmpty()) {
            log.warn("현재가를 구할 수 없는 종목 {}개는 보유 평가 시 평단가로 대체합니다: {}", missing.size(), missing);
        }
        return priceByStock;
    }

    /**
     * 총자산 = 현금 잔액 + Σ(보유수량 × 현재가).
     * 현재가를 못 구한 종목은 평단가(원가)로 평가해 손익 0으로 두고, 0원으로 사라지지 않게 한다.
     */
    private long totalAsset(long balance, List<Holding> holdings, Map<Long, Long> priceByStock) {
        long value = balance;
        for (Holding holding : holdings) {
            long price = priceByStock.getOrDefault(holding.getStockId(), holding.getAveragePrice());
            value += holding.getQuantity() * price;
        }
        return value;
    }

    /** profit·returnRate 각각 내림차순 순위를 매겨 RankingEntry 목록을 만든다. 동점은 userId 오름차순으로 결정한다. */
    private List<RankingEntry> rankAndBuild(List<Perf> perfs) {
        Map<Long, Integer> profitRank = rankBy(perfs,
                Comparator.comparingLong(Perf::profit).reversed().thenComparing(Perf::userId));
        Map<Long, Integer> returnRateRank = rankBy(perfs,
                Comparator.comparing(Perf::returnRate).reversed().thenComparing(Perf::userId));

        return perfs.stream()
                .map(p -> new RankingEntry(p.userId(), p.profit(), p.returnRate(),
                        profitRank.get(p.userId()), returnRateRank.get(p.userId())))
                .toList();
    }

    private Map<Long, Integer> rankBy(List<Perf> perfs, Comparator<Perf> order) {
        List<Perf> sorted = perfs.stream().sorted(order).toList();
        Map<Long, Integer> ranks = new HashMap<>();
        for (int i = 0; i < sorted.size(); i++) {
            ranks.put(sorted.get(i).userId(), i + 1);
        }
        return ranks;
    }

    /** 유저당 1행인 일별 스냅샷 목록을 userId 로 색인한다. */
    private Map<Long, PortfolioDailySnapshot> byUserId(List<PortfolioDailySnapshot> snapshots) {
        Map<Long, PortfolioDailySnapshot> map = new HashMap<>();
        for (PortfolioDailySnapshot snapshot : snapshots) {
            map.put(snapshot.getUserId(), snapshot);
        }
        return map;
    }

    private Map<Long, Long> toAmountMap(List<UserRewardSum> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (UserRewardSum row : rows) {
            map.put(row.getUserId(), row.getTotal());
        }
        return map;
    }

    /** 순위 산정 전, 한 유저의 산출된 성과를 담는 내부 값. */
    private record Perf(Long userId, long profit, BigDecimal returnRate) {
    }

    /** refresh()와 실시간 보드 계산이 공유하는 배치 조회 결과 묶음. */
    private record BatchContext(
            Map<Long, Long> priceByStock,
            Map<Long, Long> injectedAllTime,
            Map<Long, Long> balanceByUser,
            Map<Long, List<Holding>> holdingsByUser,
            Set<Long> tradedUserIds) {
    }

    /**
     * 실시간 broadcast용 랭킹 보드 한 행. 프론트가 수익률·손익 어느 기준으로도 정렬할 수 있도록 두 순위를 함께 담는다.
     *
     * @param characterId    캐릭터 식별자
     * @param nickname       닉네임
     * @param profit         누적 손익금(원)
     * @param returnRate     누적 수익률(%, 소수 4자리 원본값 — 표시 반올림은 발행 측에서)
     * @param profitRank     손익금 내림차순 순위(1 = 최고)
     * @param returnRateRank 수익률 내림차순 순위(1 = 최고)
     */
    public record RankingBoardRow(
            Long characterId,
            String nickname,
            long profit,
            BigDecimal returnRate,
            int profitRank,
            int returnRateRank) {
    }
}
