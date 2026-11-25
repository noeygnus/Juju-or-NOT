package com.nhyh.joojoo.domain.ranking.service;

import com.nhyh.joojoo.domain.ranking.entity.PortfolioDailySnapshot;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransactionType;
import com.nhyh.joojoo.domain.wallet.repository.MoneyTransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 한 유저의 투자 성과(일별 손익, 누적 손익·수익률)를 산출하는 읽기 전용 공용 계산기.
 *
 * <p>누적 수익률 = 누적 손익 ÷ 원금(누적 코인 유입액). 유저가 "받은 코인 대비 얼마 벌었나"로 바로
 * 검산할 수 있고, <b>수익금과 수익률의 부호가 항상 일치</b>한다(수익금 양수면 수익률도 양수). 예전엔
 * TWR(일별 수익률의 곱)을 썼으나, 수익금은 양수인데 TWR은 음수로 나오는 등 유저가 버그로 오해하기
 * 쉬워 단순 비율로 바꿨다.
 *
 * <p>랭킹 스냅샷 적재({@code RankingSnapshotService})와 프로필 성과({@code PortfolioSummaryService})가
 * <b>같은 수익률 정의</b>를 공유하도록 계산을 한 곳에 모은다. 스냅샷을 쓰지 않으므로(부수효과 없음)
 * 조회 요청 경로에서도 그대로 호출할 수 있다.
 */
@Component
@RequiredArgsConstructor
public class UserPerformanceCalculator {

    private final MoneyTransactionRepository moneyTransactionRepository;

    /**
     * 현재 총자산과 누적 유입액으로 성과 지표를 계산한다.
     *
     * @param userId     대상 유저
     * @param tradingDay 현재 거래일
     * @param totalAsset 현재 총자산(현금 + 보유주식 평가액) — 호출측이 현재가로 산정해 전달
     * @param injected   누적 코인 유입액(전체 기간 GAME_REWARD 합)
     * @param history    해당 유저의 일별 스냅샷 이력(날짜 오름차순) — 호출측이 로드해 전달(중복 조회 방지)
     */
    public UserPerformance compute(Long userId, LocalDate tradingDay, long totalAsset, long injected,
                                   List<PortfolioDailySnapshot> history) {
        // 오늘 이전 마지막 행 = 직전 구간의 종료 스냅샷.
        PortfolioDailySnapshot prevSnapshot = history.stream()
                .filter(s -> s.getSnapshotDate().isBefore(tradingDay))
                .reduce((first, second) -> second)
                .orElse(null);
        // 유입액은 "직전 스냅샷을 찍은 시점 이후" 들어온 코인만 센다(직전 자산이 그 시점 잔액을 이미 반영).
        // 이래야 밤샘 보상·스케줄러 공백 구간의 유입이 수익으로 새지 않는다. 최초 스냅샷이면 전체 유입액이 곧 원금이다.
        long inflowSincePrev = prevSnapshot != null
                ? moneyTransactionRepository.sumSince(
                        MoneyTransactionType.GAME_REWARD, userId, prevSnapshot.getUpdatedAt())
                : 0L;

        return computeFromPrevious(totalAsset, injected, prevSnapshot, inflowSincePrev);
    }

    /**
     * 직전 스냅샷과 그 이후 유입액을 호출측이 이미 준비한 경우의 계산. <b>DB 를 조회하지 않는다.</b>
     *
     * <p>전 유저를 한 번에 처리하는 랭킹 스냅샷 갱신이 직전 스냅샷·구간 유입액을 유저별로 조회하지 않고(N+1 회피)
     * 일괄 조회한 값을 넘기기 위해 분리했다. {@link #compute}와 계산 규칙이 같다(compute 가 이 메서드에 위임한다).
     *
     * @param totalAsset      현재 총자산(현금 + 보유주식 평가액)
     * @param injected        누적 코인 유입액(전체 기간 GAME_REWARD 합)
     * @param prevSnapshot    오늘 이전 가장 최근 일별 스냅샷. 없으면(최초 스냅샷) null
     * @param inflowSincePrev prevSnapshot 갱신 시각(updatedAt) 이후(배타) GAME_REWARD 합. prevSnapshot 이 null 이면 무시된다
     */
    public UserPerformance computeFromPrevious(long totalAsset, long injected,
                                               PortfolioDailySnapshot prevSnapshot, long inflowSincePrev) {
        long prevAsset = prevSnapshot != null ? prevSnapshot.getTotalAsset() : 0L;
        // 최초 스냅샷이면 직전 구간이 없으므로 전체 유입액이 곧 이번 구간 유입(원금)이다.
        long inflow = prevSnapshot != null ? inflowSincePrev : injected;

        // 구간 순수 주식 손익 = 총자산 − 직전 총자산 − 구간 내 유입액(유입은 외부 자본이므로 성과에서 제외).
        long dailyPnl = totalAsset - prevAsset - inflow;
        // 일별 수익률 = 그날 손익 ÷ 그날 굴린 원금(직전 총자산 + 당일 유입). 현재 화면엔 노출하지 않고
        // 일별 성과 이력용으로만 보관한다(유입도 분모에 넣어야 코인 크게 받은 날 수익률이 부풀지 않음).
        long base = prevAsset + inflow;
        BigDecimal dailyReturnRate = ratePercent(dailyPnl, base);

        // 누적 손익·수익률(랭킹·프로필 표시값). 일별 이력과 무관하므로 공용 메서드로 뽑아 재사용한다.
        CumulativePerformance cumulative = computeCumulative(totalAsset, injected);

        return new UserPerformance(totalAsset, dailyPnl, dailyReturnRate,
                cumulative.totalPnl(), cumulative.returnRate());
    }

    /**
     * 누적 손익·수익률만 계산한다(일별 이력 불필요). 누적 손익 = 총자산 − 누적 유입액,
     * 수익률 = 누적 손익 ÷ 원금(누적 유입액)이라 현재 총자산과 유입액만 있으면 산출된다.
     *
     * <p>일별 손익이 필요 없는 경로(랭킹 실시간 broadcast 등)에서 유저별 스냅샷 이력을 로드하지 않고 쓰기 위해
     * 분리했다. 수익률은 누적 손익과 같은 두 값으로 만든 단순 비율이라 손익금과 부호가 항상 일치한다.
     * injected=0(유입 이력 없음)이면 수익률은 0.
     */
    public CumulativePerformance computeCumulative(long totalAsset, long injected) {
        long totalPnl = totalAsset - injected;
        return new CumulativePerformance(totalPnl, ratePercent(totalPnl, injected));
    }

    /** 누적 성과(손익금·수익률). {@link #compute}와 실시간 랭킹 경로가 같은 수익률 정의를 공유하도록 분리한 값. */
    public record CumulativePerformance(long totalPnl, BigDecimal returnRate) {
    }

    /** (분자/분모)×100 을 소수 4자리로. 분모가 0이면 0. (정밀도 확보를 위해 내부는 8자리로 나눈 뒤 4자리로 맞춘다) */
    private BigDecimal ratePercent(long numerator, long denominator) {
        if (denominator == 0) {
            return BigDecimal.ZERO.setScale(4);
        }
        return BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), 8, RoundingMode.HALF_UP)
                .movePointRight(2)
                .setScale(4, RoundingMode.HALF_UP);
    }
}
