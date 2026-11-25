package com.nhyh.joojoo.domain.ranking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.nhyh.joojoo.domain.ranking.entity.PortfolioDailySnapshot;
import com.nhyh.joojoo.domain.wallet.repository.MoneyTransactionRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserPerformanceCalculatorTest {

    static final Long USER_ID = 7L;
    static final LocalDate TRADING_DAY = LocalDate.of(2026, 9, 4);

    @Mock
    MoneyTransactionRepository moneyTransactionRepository;

    @InjectMocks
    UserPerformanceCalculator calculator;

    @Test
    @DisplayName("누적 수익률 = 누적 손익 ÷ 원금(누적 유입). 최초 구간은 유입 조회 없이 유입액을 원금으로 쓴다")
    void compute_totalReturnRateIsPnlOverInjected() {
        UserPerformance perf = calculator.compute(
                USER_ID, TRADING_DAY, 11_000_000L, 10_000_000L, List.of());

        assertThat(perf.totalPnl()).isEqualTo(1_000_000L);                          // 11M − 원금 10M
        assertThat(perf.totalReturnRate()).isEqualByComparingTo(new BigDecimal("10")); // 1M / 10M
        assertThat(perf.dailyPnl()).isEqualTo(1_000_000L);                          // 최초 구간: 11M − 0 − 10M
        then(moneyTransactionRepository).shouldHaveNoInteractions();                // 최초 구간은 sumSince 미호출
    }

    @Test
    @DisplayName("수익금이 양수면 수익률도 항상 양수다 (과거에 큰 손실 구간이 있어도 TWR처럼 음수로 뒤집히지 않음)")
    void compute_positiveProfitAlwaysPositiveRate() {
        // 과거에 -50% 손실 확정 구간이 있어도, 누적 손익이 양수면 수익률은 양수여야 한다.
        // (예전 TWR이었다면 직전 -50% 가 곱해져 음수로 뒤집혔을 상황)
        PortfolioDailySnapshot prev = snapshot(LocalDate.of(2026, 9, 3), 500_000L, new BigDecimal("-50.0000"));
        given(moneyTransactionRepository.sumSince(any(), any(), any())).willReturn(9_500_000L);

        UserPerformance perf = calculator.compute(
                USER_ID, TRADING_DAY, 10_070_000L, 10_000_000L, List.of(prev));

        assertThat(perf.totalPnl()).isEqualTo(70_000L);                             // 10.07M − 원금 10M, 양수
        assertThat(perf.totalReturnRate()).isEqualByComparingTo(new BigDecimal("0.7")); // 70,000 / 10M, 양수
    }

    @Test
    @DisplayName("원금(누적 유입)이 0이면 수익률은 0")
    void compute_zeroInjectedGivesZeroRate() {
        UserPerformance perf = calculator.compute(USER_ID, TRADING_DAY, 0L, 0L, List.of());

        assertThat(perf.totalReturnRate()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("장중 게임 보상은 dailyPnl(순수 주식 손익)에서 외부 유입으로 제외된다")
    void compute_gameRewardExcludedFromDailyPnl() {
        // 직전 종료 10,000,000. 오늘: 주식 -30,000 + 게임보상 +100,000 → 총자산 10,070,000
        PortfolioDailySnapshot prev = snapshot(LocalDate.of(2026, 9, 3), 10_000_000L, BigDecimal.ZERO);
        given(moneyTransactionRepository.sumSince(any(), any(), any())).willReturn(100_000L); // 오늘 유입 10만

        UserPerformance perf = calculator.compute(
                USER_ID, TRADING_DAY, 10_070_000L, 100_000L, List.of(prev));

        // 보상 10만을 빼야 순수 주식 손익 −30,000 이 남는다 (보상으로 손익이 오르지 않음)
        assertThat(perf.dailyPnl()).isEqualTo(-30_000L);
        // 일별 수익률 분모 = 직전 자산 10,000,000 + 당일 유입 100,000 = 10,100,000 (유입도 굴린 원금이므로 포함)
        assertThat(perf.dailyReturnRate()).isEqualByComparingTo(new BigDecimal("-0.2970"));
    }

    @Test
    @DisplayName("일별 수익률 분모는 당일 유입까지 포함한 원금이다 (어제 자산만 쓰면 과대 계상)")
    void compute_dailyReturnRateBaseIncludesInflow() {
        // 어제 마감 100만. 오늘 게임보상 300만을 받아 그 돈까지 굴려 주식 20만 순이익 → 총자산 420만
        PortfolioDailySnapshot prev = snapshot(LocalDate.of(2026, 9, 3), 1_000_000L, BigDecimal.ZERO);
        given(moneyTransactionRepository.sumSince(any(), any(), any())).willReturn(3_000_000L); // 오늘 유입 300만

        UserPerformance perf = calculator.compute(
                USER_ID, TRADING_DAY, 4_200_000L, 4_000_000L, List.of(prev));

        assertThat(perf.dailyPnl()).isEqualTo(200_000L);                            // 420만 − 100만 − 300만(유입)
        // 분모 = 100만 + 300만 = 400만 → 5%. (어제 자산 100만만 쓰면 20%로 과대 계상되던 버그)
        assertThat(perf.dailyReturnRate()).isEqualByComparingTo(new BigDecimal("5"));
    }

    @Test
    @DisplayName("computeFromPrevious: 넘겨받은 직전 스냅샷·구간 유입액으로 compute 와 같은 값을 내고 DB 는 조회하지 않는다")
    void computeFromPrevious_matchesCompute_withoutDbAccess() {
        PortfolioDailySnapshot prev = snapshot(LocalDate.of(2026, 9, 3), 1_000_000L, BigDecimal.ZERO);

        UserPerformance perf = calculator.computeFromPrevious(4_200_000L, 4_000_000L, prev, 3_000_000L);

        // compute_dailyReturnRateBaseIncludesInflow 와 같은 입력 → 같은 결과(일괄 조회 경로와 단건 경로의 규칙 일치).
        assertThat(perf.dailyPnl()).isEqualTo(200_000L);
        assertThat(perf.dailyReturnRate()).isEqualByComparingTo(new BigDecimal("5"));
        assertThat(perf.totalPnl()).isEqualTo(200_000L);
        then(moneyTransactionRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("computeFromPrevious: 직전 스냅샷이 없으면(최초) 넘겨받은 유입액은 무시하고 전체 유입액을 원금으로 쓴다")
    void computeFromPrevious_firstSnapshotUsesInjected() {
        UserPerformance perf = calculator.computeFromPrevious(1_100_000L, 1_000_000L, null, 999L);

        assertThat(perf.dailyPnl()).isEqualTo(100_000L);                             // 110만 − 0 − 100만(전체 유입)
        assertThat(perf.dailyReturnRate()).isEqualByComparingTo(new BigDecimal("10"));
        then(moneyTransactionRepository).shouldHaveNoInteractions();
    }

    private PortfolioDailySnapshot snapshot(LocalDate date, long totalAsset, BigDecimal dailyReturnRate) {
        return PortfolioDailySnapshot.of(date, USER_ID, totalAsset, 0L, dailyReturnRate);
    }
}
