package com.nhyh.joojoo.domain.portfolio.service;

import com.nhyh.joojoo.domain.portfolio.dto.AssetSummaryResponse;
import com.nhyh.joojoo.domain.ranking.entity.PortfolioDailySnapshot;
import com.nhyh.joojoo.domain.ranking.repository.PortfolioDailySnapshotRepository;
import com.nhyh.joojoo.domain.ranking.service.UserPerformance;
import com.nhyh.joojoo.domain.ranking.service.UserPerformanceCalculator;
import com.nhyh.joojoo.domain.ranking.service.UserPerformanceCalculator.CumulativePerformance;
import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransactionType;
import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.MoneyTransactionRepository;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.util.Percentages;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 자산 현황 조회. 현재 시세로 보유 주식을 평가해 총자산·주식 평가손익을 산정한다.
 *
 * <p>게임 보상은 실제 투자 가능한 현금이므로 총자산/매수 가능 금액에는 포함하되, 주식 평가손익·평가수익률에는
 * 영향을 주지 않는다(평가액−매입액만 반영). 자산현황 화면의 '총 손익/총 수익률'은 랭킹과 동일한
 * 누적 기준(총자산 − 누적 유입원금)이라 {@link UserPerformanceCalculator}로 함께 산출한다.
 * 일별 손익 이력까지 필요한 프로필 등의 성과 지표는 {@link #getPerformance}가 담당한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PortfolioSummaryService {

    private final ActiveUserGuard activeUserGuard;
    private final WalletRepository walletRepository;
    private final HoldingRepository holdingRepository;
    private final GameQuoteService gameQuoteService;
    private final MoneyTransactionRepository moneyTransactionRepository;
    private final PortfolioDailySnapshotRepository snapshotRepository;
    private final UserPerformanceCalculator userPerformanceCalculator;
    private final GameClock gameClock;

    /**
     * 로그인 사용자의 자산 현황(총자산·주식 평가손익·매수 가능 금액·누적 손익/수익률)을 현재 시세 기준으로 조립한다.
     * 누적 성과는 일별 이력이 필요 없는 {@code computeCumulative}로 원금 합계 1쿼리만 써 고빈도 호출 부담을 낮춘다.
     */
    public AssetSummaryResponse getSummary(Long userId) {
        activeUserGuard.requireActive(userId);

        Wallet wallet = walletRepository.findById(userId).orElse(null);
        long balance = wallet != null ? wallet.getBalance() : 0L;
        // '매수 가능 금액'은 지정가 예약으로 선점된 금액(reservedBalance)을 제외한 가용현금이어야 한다.
        // 예약 접수 시 잠긴 돈이 즉시 반영되도록 총잔액이 아닌 availableBalance 를 쓴다.
        long availableCash = wallet != null ? wallet.availableBalance() : 0L;
        HoldingValuation valuation = evaluateHoldings(userId);

        long stockPnl = valuation.stockEvaluationAmount() - valuation.totalPurchaseAmount();
        // 평가 수익률은 홀딩 조회와 동일 헬퍼(2자리)를 써 화면 간 값이 일치하게 한다. 전체 자산 대비 아님.
        BigDecimal stockReturnRate = Percentages.percent(stockPnl, valuation.totalPurchaseAmount());
        // 총자산은 예약 선점분도 여전히 내 자산이므로 총잔액(balance) 기준으로 산정한다(랭킹 수익률과 동일 기준).
        // 게임 보상은 현금이므로 총자산에 포함된다(투자 가능 자금).
        long totalAsset = balance + valuation.stockEvaluationAmount();

        // 자산현황 '총 손익/총 수익률'은 랭킹과 동일한 누적 기준(총자산 − 누적 유입원금)으로 산정한다.
        // 일별 이력은 필요 없으므로 computeCumulative로 원금 합계 1쿼리만 사용(고빈도 호출 부담 최소화).
        long injected = moneyTransactionRepository.sumByTypeAndUser(MoneyTransactionType.GAME_REWARD, userId);
        CumulativePerformance cumulative = userPerformanceCalculator.computeCumulative(totalAsset, injected);
        // 계산기는 4자리로 주므로 화면 표기에 맞춰 2자리로 반올림한다.
        BigDecimal totalReturnRate = cumulative.returnRate().setScale(2, RoundingMode.HALF_UP);

        return new AssetSummaryResponse(
                totalAsset, stockPnl, stockReturnRate, availableCash,
                cumulative.totalPnl(), totalReturnRate);
    }

    /**
     * 유저 단위 라이브 투자 성과(총자산·누적 주식 손익·누적 수익률 등)를 산출한다. 프로필 등 성과 지표가 필요한 곳에서 쓴다.
     * 랭킹 적재와 동일한 계산기를 현재가 기준으로 호출해 랭킹 수익률과 값이 어긋나지 않게 한다
     * (게임 보상은 계산기가 외부 자금 유입으로 처리). 반환값의 수익률은 4자리이므로 응답 레이어에서 2자리로 반올림한다.
     */
    public UserPerformance getPerformance(Long userId) {
        activeUserGuard.requireActive(userId);

        // 총자산은 예약 선점분 포함 총잔액 기준(랭킹 계산기와 동일). 매수 가능 금액과 달리 여기선 가용현금이 아니다.
        long balance = walletBalance(userId);
        long totalAsset = balance + evaluateHoldings(userId).stockEvaluationAmount();

        // 누적 유입액(전체 GAME_REWARD). 손익의 원금이자, 수익률의 분모(원금)로 쓰인다.
        long injected = moneyTransactionRepository.sumByTypeAndUser(MoneyTransactionType.GAME_REWARD, userId);
        LocalDate tradingDay = gameClock.currentTradingDay();
        List<PortfolioDailySnapshot> history = snapshotRepository.findByUserIdOrderBySnapshotDateAsc(userId);

        return userPerformanceCalculator.compute(userId, tradingDay, totalAsset, injected, history);
    }

    /** 총잔액(예약 선점분 포함). 총자산 산정용이며, '매수 가능 금액'(가용현금)과는 다르다. */
    private long walletBalance(Long userId) {
        return walletRepository.findById(userId)
                .map(Wallet::getBalance)
                .orElse(0L);
    }

    /** 보유 주식을 현재가로 평가해 매입액·평가액을 합산한다. 0주는 제외, 시세 없으면 MARKET_DATA_NOT_FOUND. */
    private HoldingValuation evaluateHoldings(Long userId) {
        long totalPurchaseAmount = 0L;
        long stockEvaluationAmount = 0L;
        for (Holding holding : holdingRepository.findByUserId(userId)) {
            if (holding.getQuantity() <= 0) {
                continue;
            }
            long currentPrice = gameQuoteService.currentQuote(holding.getStockId())
                    .orElseThrow(() -> new CustomException(ErrorCode.MARKET_DATA_NOT_FOUND))
                    .currentPrice();
            totalPurchaseAmount += holding.getQuantity() * holding.getAveragePrice();
            stockEvaluationAmount += holding.getQuantity() * currentPrice;
        }
        return new HoldingValuation(totalPurchaseAmount, stockEvaluationAmount);
    }

    private record HoldingValuation(long totalPurchaseAmount, long stockEvaluationAmount) {
    }
}
