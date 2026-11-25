package com.nhyh.joojoo.domain.game.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.nhyh.joojoo.domain.game.dto.GameFinishRequest;
import com.nhyh.joojoo.domain.game.dto.GameFinishResponse;
import com.nhyh.joojoo.domain.game.entity.GameResult;
import com.nhyh.joojoo.domain.game.entity.GameSession;
import com.nhyh.joojoo.domain.game.entity.GameType;
import com.nhyh.joojoo.domain.game.repository.GameResultRepository;
import com.nhyh.joojoo.domain.game.repository.GameSessionRepository;
import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 실제 PostgreSQL(Testcontainers)에서 게임 동시 중복 종료의 멱등성을 검증한다.
 * 단위 테스트는 저장소를 mock 으로 대체하므로, UNIQUE 대기·abort·REQUIRES_NEW 롤백 후 재조회가
 * 실제 DB 에서 맞물리는지는 여기서만 확인할 수 있다. (Docker 필요)
 */
@SpringBootTest(properties = {
        "spring.jpa.show-sql=false",
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false",
        "game.engine.enabled=false",
        "messaging.outbox.relay.enabled=false",
        "jwt.secret=integration-test-dummy-secret-0123456789abcdef",
        "oauth.providers.google.client-id=dummy",
        "oauth.providers.google.client-secret=dummy",
        "oauth.providers.google.redirect-uri=http://localhost/dummy",
        "oauth.providers.ssafy.client-id=dummy",
        "oauth.providers.ssafy.client-secret=dummy",
        "oauth.providers.ssafy.redirect-uri=http://localhost/dummy",
        "krx.stock-price.base-url=http://localhost/dummy",
        "krx.stock-price.service-key=dummy",
        "krx.etf-price.base-url=http://localhost/dummy",
        "krx.etf-price.service-key=dummy",
})
@Testcontainers
class GameFinishConcurrencyIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16");

    // 채팅 응답 Redis Pub/Sub 리스너 컨테이너가 부팅 시 연결하므로 Redis 도 띄운다.
    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    GameSessionService gameSessionService;
    @Autowired
    UserRepository userRepository;
    @Autowired
    WalletRepository walletRepository;
    @Autowired
    GameSessionRepository gameSessionRepository;
    @Autowired
    GameResultRepository gameResultRepository;
    @Autowired
    PlatformTransactionManager transactionManager;
    @Autowired
    JdbcTemplate jdbcTemplate;

    private final ExecutorService executor = Executors.newFixedThreadPool(10);

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    @DisplayName("먼저 INSERT 한 트랜잭션이 커밋될 때까지 대기하던 종료 요청은 UNIQUE 위반 후 먼저 커밋된 결과를 반환하고 지갑·원장을 건드리지 않는다")
    void 대기_중이던_종료_요청은_먼저_커밋된_결과로_멱등_응답() throws Exception {
        Long userId = seedUser();
        Long sessionId = seedSession(userId);
        CountDownLatch inserted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        // 요청 A 역할: game_results 를 먼저 INSERT 하고 커밋하지 않은 채 대기한다.
        Future<GameResult> first = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
            GameResult saved = gameResultRepository.save(GameResult.builder()
                    .gameSessionId(sessionId)
                    .correctCount(0)
                    .wrongCount(0)
                    .collectedCoinCount(3)
                    .collectedMoneyBagCount(0)
                    .collisionCount(0)
                    .totalReward(4_500L)
                    .build());
            inserted.countDown();
            awaitQuietly(release);
            gameSessionRepository.findById(sessionId).orElseThrow().finish(Instant.now());
            return saved;
        }));
        assertThat(inserted.await(10, TimeUnit.SECONDS)).isTrue();

        // 요청 B: 세션이 아직 진행 중으로 보이므로 정산까지 진행하고, 같은 키 INSERT 에서 A 를 기다린다.
        Future<GameFinishResponse> second = executor.submit(() ->
                gameSessionService.finishGame(userId, sessionId, new GameFinishRequest(99, 0, 0)));
        assertThat(waitUntilSomeoneBlockedOnLock()).as("B 가 UNIQUE 인덱스 잠금에서 대기해야 한다").isTrue();

        release.countDown();
        first.get(10, TimeUnit.SECONDS);
        GameFinishResponse response = second.get(20, TimeUnit.SECONDS);

        // B 는 자기 입력(코인 99)이 아니라 A 가 커밋한 결과를 받는다.
        assertThat(response.collectedCoinCount()).isEqualTo(3);
        assertThat(response.totalReward()).isEqualTo(4_500L);
        assertThat(response.status()).isEqualTo("FINISHED");
        // B 의 정산 트랜잭션은 롤백되어 결과 1행 외에 지갑·원장 변화가 없다. (A 역할은 지갑을 건드리지 않았다)
        assertThat(countResults(sessionId)).isEqualTo(1);
        assertThat(countLedger(userId)).isZero();
        assertThat(balance(userId)).isZero();
    }

    @Test
    @DisplayName("같은 세션에 종료 요청 10개가 동시에 들어와도 모두 성공하고 같은 결과를 받으며, 보상은 한 번만 적립된다")
    void 동시_종료_요청_10개_모두_같은_결과_보상은_1회() throws Exception {
        Long userId = seedUser();
        Long sessionId = seedSession(userId);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<GameFinishResponse>> futures = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            int coins = i + 1; // 요청마다 다른 값을 보내 어느 요청의 결과가 남았는지 구분한다
            Callable<GameFinishResponse> call = () -> {
                start.await();
                return gameSessionService.finishGame(userId, sessionId, new GameFinishRequest(coins, 0, 0));
            };
            futures.add(executor.submit(call));
        }
        start.countDown();

        List<GameFinishResponse> responses = new ArrayList<>();
        for (Future<GameFinishResponse> f : futures) {
            responses.add(f.get(30, TimeUnit.SECONDS)); // 하나라도 예외(500)면 여기서 실패한다
        }

        long storedReward = jdbcTemplate.queryForObject(
                "select total_reward from game_results where game_session_id = ?", Long.class, sessionId);
        assertThat(responses).extracting(GameFinishResponse::totalReward).containsOnly(storedReward);
        assertThat(responses).extracting(GameFinishResponse::status).containsOnly("FINISHED");
        assertThat(countResults(sessionId)).isEqualTo(1);
        assertThat(countLedger(userId)).isEqualTo(1);
        assertThat(balance(userId)).isEqualTo(storedReward);
    }

    @Test
    @DisplayName("주문 체결이 지갑을 FOR UPDATE로 잠그고 있는 동안 게임을 종료하면, 잠금이 풀릴 때까지 기다렸다가 두 변경을 모두 반영해 정산한다")
    void 주문_체결과_겹친_게임_종료는_대기_후_두_변경_모두_반영() throws Exception {
        Long userId = seedUser();
        Long sessionId = seedSession(userId);
        jdbcTemplate.update("update wallets set balance = 1000000 where user_id = ?", userId);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        // 주문 체결 역할: 주문 쪽과 같은 방식으로 지갑을 잠그고 100,000원을 차감한 뒤, 커밋하지 않은 채 대기한다.
        Future<?> order = executor.submit(() -> new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            Wallet wallet = walletRepository.findByUserIdForUpdate(userId).orElseThrow();
            wallet.debit(100_000L);
            locked.countDown();
            awaitQuietly(release);
        }));
        assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

        // 게임 종료: 지갑 잠금에서 대기해야 한다.
        Future<GameFinishResponse> game = executor.submit(() ->
                gameSessionService.finishGame(userId, sessionId, new GameFinishRequest(10, 0, 0)));
        assertThat(waitUntilSomeoneBlockedOnLock()).as("게임 정산이 지갑 행 잠금에서 대기해야 한다").isTrue();

        release.countDown();
        order.get(10, TimeUnit.SECONDS);
        GameFinishResponse response = game.get(20, TimeUnit.SECONDS); // @Version 충돌이면 여기서 예외로 실패한다

        // 보상: 코인 10 * 1,000 * 1.5(경제 러닝 퀴즈) = 15,000. 주문 차감과 게임 적립이 모두 반영되어야 한다.
        assertThat(response.totalReward()).isEqualTo(15_000L);
        assertThat(balance(userId)).isEqualTo(1_000_000L - 100_000L + 15_000L);
        assertThat(countLedger(userId)).isEqualTo(1);
        Long walletAfter = jdbcTemplate.queryForObject(
                "select wallet_after from money_transactions where user_id = ?", Long.class, userId);
        assertThat(walletAfter).isEqualTo(915_000L);
    }

    // ----- helpers -----

    private Long seedUser() {
        User user = User.createPending();
        user.completeOnboarding("동시성" + SEQ.incrementAndGet() + "_" + System.nanoTime() % 100000, 1L);
        Long userId = userRepository.save(user).getId();
        walletRepository.save(Wallet.createEmpty(userId));
        return userId;
    }

    private Long seedSession(Long userId) {
        return gameSessionRepository.save(
                GameSession.start(userId, GameType.ECONOMY_RUNNING_QUIZ, Instant.now())).getId();
    }

    private boolean waitUntilSomeoneBlockedOnLock() throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < deadline) {
            Integer waiting = jdbcTemplate.queryForObject(
                    "select count(*) from pg_stat_activity where wait_event_type = 'Lock'", Integer.class);
            if (waiting != null && waiting > 0) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    private int countResults(Long sessionId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from game_results where game_session_id = ?", Integer.class, sessionId);
    }

    private int countLedger(Long userId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from money_transactions where user_id = ?", Integer.class, userId);
    }

    private long balance(Long userId) {
        return jdbcTemplate.queryForObject(
                "select balance from wallets where user_id = ?", Long.class, userId);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(15, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
