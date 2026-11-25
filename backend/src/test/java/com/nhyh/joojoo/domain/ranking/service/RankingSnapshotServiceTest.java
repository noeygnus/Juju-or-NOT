package com.nhyh.joojoo.domain.ranking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.ranking.entity.PortfolioDailySnapshot;
import com.nhyh.joojoo.domain.ranking.service.RankingSnapshotService.RankingBoardRow;
import com.nhyh.joojoo.domain.ranking.service.UserPerformanceCalculator.CumulativePerformance;
import com.nhyh.joojoo.domain.ranking.repository.PortfolioDailySnapshotRepository;
import com.nhyh.joojoo.domain.ranking.writer.RankingEntry;
import com.nhyh.joojoo.domain.ranking.writer.RankingRedisWriter;
import com.nhyh.joojoo.domain.ranking.writer.RankingSnapshotWriter;
import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.domain.wallet.entity.MoneyTransactionType;
import com.nhyh.joojoo.domain.wallet.repository.MoneyTransactionRepository;
import com.nhyh.joojoo.domain.wallet.repository.UserRewardSum;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.repository.TradeRepository;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Collection;
import org.hibernate.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

@ExtendWith(MockitoExtension.class)
class RankingSnapshotServiceTest {

    @Mock
    UserRepository userRepository;
    @Mock
    WalletRepository walletRepository;
    @Mock
    HoldingRepository holdingRepository;
    @Mock
    MoneyTransactionRepository moneyTransactionRepository;
    @Mock
    PortfolioDailySnapshotRepository portfolioRepository;
    @Mock
    StockRepository stockRepository;
    @Mock
    GameQuoteService gameQuoteService;
    @Mock
    GameClock gameClock;
    @Mock
    RankingSnapshotWriter rankingSnapshotWriter;
    @Mock
    RankingRedisWriter rankingRedisWriter;
    @Mock
    ObjectProvider<EngineLeadership> engineLeadership;
    @Mock
    UserPerformanceCalculator userPerformanceCalculator;
    @Mock
    TradeRepository tradeRepository;
    @Mock
    EntityManager entityManager;
    @Mock
    Session session;

    RankingSnapshotService rankingSnapshotService;

    @Captor
    ArgumentCaptor<List<RankingEntry>> entriesCaptor;
    @Captor
    ArgumentCaptor<Collection<PortfolioDailySnapshot>> newSnapshotsCaptor;

    // RankingRedisWriter 가 RankingSnapshotWriter 의 하위 타입이라 @InjectMocks 는 두 mock 사이에서 모호해진다.
    // (전체 실행 순서에 따라 rankingSnapshotWriter 필드에 엉뚱한 mock 이 주입될 수 있음) → 생성자로 명시 주입한다.
    @BeforeEach
    void setUp() {
        rankingSnapshotService = new RankingSnapshotService(
                userRepository, walletRepository, holdingRepository, moneyTransactionRepository,
                portfolioRepository, stockRepository, gameQuoteService, gameClock,
                rankingSnapshotWriter, rankingRedisWriter, engineLeadership,
                userPerformanceCalculator, tradeRepository, entityManager);
    }

    /** refresh() 는 세션 단위 JDBC 배치 크기를 먼저 설정한다. */
    private void stubSession() {
        given(entityManager.unwrap(Session.class)).willReturn(session);
    }

    /** 자산 평가용 배치 조회(지갑·보유·종목·누적 유입)를 비워 둔다. */
    private void stubEmptyAssetLookups() {
        given(walletRepository.findAll()).willReturn(List.of());
        given(holdingRepository.findAll()).willReturn(List.of());
        given(stockRepository.findAll()).willReturn(List.of());
        given(moneyTransactionRepository.sumByUser(MoneyTransactionType.GAME_REWARD))
                .willReturn(List.of());
    }

    /** 일별 성과용 배치 조회(직전 스냅샷·오늘 행·구간 유입)를 비워 둔다. */
    private void stubEmptySnapshotLookups(LocalDate tradingDay) {
        given(portfolioRepository.findLatestBefore(tradingDay)).willReturn(List.of());
        given(portfolioRepository.findBySnapshotDate(tradingDay)).willReturn(List.of());
        given(moneyTransactionRepository.sumSinceLatestSnapshotBefore(MoneyTransactionType.GAME_REWARD, tradingDay))
                .willReturn(List.of());
    }

    @Test
    @DisplayName("실제 매매(체결) 이력이 있는 유저만 랭킹에 올린다 — 거래 없는 유저는 제외")
    void refresh_excludesUsersWithoutTrades() {
        LocalDate tradingDay = LocalDate.of(2026, 9, 17);
        given(gameClock.currentTradingDay()).willReturn(tradingDay);
        stubSession();

        // 유저 1(매매 있음), 유저 2(매매 없음) 둘 다 활성.
        List<User> users = List.of(user(1L), user(2L));
        given(userRepository.findByStatus(UserStatus.ACTIVE)).willReturn(users);
        // 배치 조회들은 비워서 성과 계산기를 스텁으로 대체(계산 세부는 이 테스트 관심사 아님).
        stubEmptyAssetLookups();
        stubEmptySnapshotLookups(tradingDay);
        given(userPerformanceCalculator.computeFromPrevious(anyLong(), anyLong(), any(), anyLong()))
                .willReturn(new UserPerformance(0L, 0L, BigDecimal.ZERO, 0L, BigDecimal.ZERO));

        // 유저 1만 체결 이력이 있다.
        given(tradeRepository.findDistinctUserIds()).willReturn(List.of(1L));

        rankingSnapshotService.refresh();

        then(rankingSnapshotWriter).should().writeAll(eq(tradingDay), entriesCaptor.capture());
        assertThat(entriesCaptor.getValue())
                .extracting(RankingEntry::userId)
                .containsExactly(1L);

        // 개인 일별 스냅샷은 매매 여부와 무관하게 두 유저 모두 새로 저장된다(프로필 이력 유지).
        then(portfolioRepository).should().saveAll(newSnapshotsCaptor.capture());
        assertThat(newSnapshotsCaptor.getValue())
                .extracting(PortfolioDailySnapshot::getUserId)
                .containsExactly(1L, 2L);
    }

    @Test
    @DisplayName("refresh: 직전 스냅샷·구간 유입액·오늘 행을 일괄 조회해 계산기에 넘기고, 유저별 조회(N+1)는 하지 않는다")
    void refresh_usesBatchLookups_withoutPerUserQueries() {
        LocalDate tradingDay = LocalDate.of(2026, 9, 17);
        given(gameClock.currentTradingDay()).willReturn(tradingDay);
        stubSession();
        List<User> users = List.of(user(1L), user(2L));
        given(userRepository.findByStatus(UserStatus.ACTIVE)).willReturn(users);
        stubEmptyAssetLookups();
        given(tradeRepository.findDistinctUserIds()).willReturn(List.of());

        // 유저 1: 직전 스냅샷 있음 + 그 이후 유입 5만 + 오늘 행 이미 있음 / 유저 2: 직전 스냅샷 없음(최초).
        PortfolioDailySnapshot prev1 = PortfolioDailySnapshot.of(
                tradingDay.minusDays(1), 1L, 1_000_000L, 0L, BigDecimal.ZERO);
        PortfolioDailySnapshot today1 = PortfolioDailySnapshot.of(tradingDay, 1L, 0L, 0L, BigDecimal.ZERO);
        given(portfolioRepository.findLatestBefore(tradingDay)).willReturn(List.of(prev1));
        given(portfolioRepository.findBySnapshotDate(tradingDay)).willReturn(List.of(today1));
        given(moneyTransactionRepository.sumSinceLatestSnapshotBefore(MoneyTransactionType.GAME_REWARD, tradingDay))
                .willReturn(List.of(rewardSum(1L, 50_000L)));
        given(userPerformanceCalculator.computeFromPrevious(anyLong(), anyLong(), any(), anyLong()))
                .willReturn(new UserPerformance(1_200_000L, 150_000L, new BigDecimal("14.2857"),
                        0L, BigDecimal.ZERO));

        rankingSnapshotService.refresh();

        // 계산기에는 유저별로 일괄 조회한 직전 스냅샷·유입액이 그대로 전달된다(유저 2는 직전 없음 → null, 0).
        then(userPerformanceCalculator).should().computeFromPrevious(0L, 0L, prev1, 50_000L);
        then(userPerformanceCalculator).should().computeFromPrevious(0L, 0L, null, 0L);

        // 오늘 행이 있던 유저 1은 변경 감지로 갱신되고, 신규 저장 대상은 유저 2뿐이다.
        assertThat(today1.getTotalAsset()).isEqualTo(1_200_000L);
        assertThat(today1.getDailyPnl()).isEqualTo(150_000L);
        then(portfolioRepository).should().saveAll(newSnapshotsCaptor.capture());
        assertThat(newSnapshotsCaptor.getValue())
                .extracting(PortfolioDailySnapshot::getUserId)
                .containsExactly(2L);

        // 유저마다 나가던 조회(전체 이력·유입액 합산·오늘 행)는 더 이상 없다. 세션 JDBC 배치도 켠다.
        then(portfolioRepository).should(never()).findByUserIdOrderBySnapshotDateAsc(anyLong());
        then(portfolioRepository).should(never()).findBySnapshotDateAndUserId(any(), anyLong());
        then(moneyTransactionRepository).should(never()).sumSince(any(), anyLong(), any());
        then(session).should().setJdbcBatchSize(org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    @DisplayName("computeReturnRateBoard: 실거래 유저만 수익률 순위 오름차순으로 계산하고 DB 쓰기는 하지 않는다")
    void computeReturnRateBoard_ranksTradersOnly_withoutDbWrites() {
        // 유저 1(수익률 30%), 유저 2(수익률 50%) 실거래 / 유저 3 거래 없음.
        User u1 = boardUser(1L, 11L, "일번");
        User u2 = boardUser(2L, 22L, "이번");
        User u3 = user(3L);   // 거래 없음 → getId만 소비(continue).
        given(userRepository.findByStatus(UserStatus.ACTIVE)).willReturn(List.of(u1, u2, u3));

        given(walletRepository.findAll()).willReturn(List.of());
        given(holdingRepository.findAll()).willReturn(List.of());
        given(stockRepository.findAll()).willReturn(List.of());
        given(moneyTransactionRepository.sumByUser(MoneyTransactionType.GAME_REWARD))
                .willReturn(List.of());
        given(tradeRepository.findDistinctUserIds()).willReturn(List.of(1L, 2L));

        given(userPerformanceCalculator.computeCumulative(anyLong(), anyLong()))
                .willReturn(new CumulativePerformance(300L, new BigDecimal("30.0000")),
                        new CumulativePerformance(500L, new BigDecimal("50.0000")));

        List<RankingBoardRow> board = rankingSnapshotService.computeReturnRateBoard();

        // 유저 3 제외, 수익률 높은 유저 2가 1위(returnRateRank=1)로 먼저 온다.
        assertThat(board).extracting(RankingBoardRow::nickname).containsExactly("이번", "일번");
        assertThat(board).extracting(RankingBoardRow::returnRateRank).containsExactly(1, 2);
        assertThat(board.get(0).characterId()).isEqualTo(22L);

        // 부수효과 없음: 스냅샷 적재·개인 일별 스냅샷 저장·유저별 이력 조회가 모두 일어나지 않는다.
        then(rankingSnapshotWriter).should(never()).writeAll(any(), any());
        then(portfolioRepository).should(never()).save(any());
        then(portfolioRepository).should(never()).saveAll(any());
        then(portfolioRepository).should(never()).findByUserIdOrderBySnapshotDateAsc(anyLong());
    }

    private User user(long id) {
        User user = org.mockito.Mockito.mock(User.class);
        given(user.getId()).willReturn(id);
        return user;
    }

    /** 랭킹에 오르는 유저: id·characterId·nickname 이 모두 소비된다. */
    private User boardUser(long id, long characterId, String nickname) {
        User user = org.mockito.Mockito.mock(User.class);
        given(user.getId()).willReturn(id);
        given(user.getCharacterId()).willReturn(characterId);
        given(user.getNickname()).willReturn(nickname);
        return user;
    }

    private UserRewardSum rewardSum(long userId, long total) {
        return new UserRewardSum() {
            @Override
            public Long getUserId() {
                return userId;
            }

            @Override
            public Long getTotal() {
                return total;
            }
        };
    }
}
