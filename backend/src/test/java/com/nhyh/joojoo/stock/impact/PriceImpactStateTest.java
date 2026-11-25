package com.nhyh.joojoo.stock.impact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.nhyh.joojoo.order.entity.OrderSide;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PriceImpactStateTest {

    private static final long SAMSUNG = 1L;
    private static final long KAKAO = 2L;

    private final PriceImpactState state = new PriceImpactState(new PriceImpactProperties(0.0005, 0.05, 0.98));

    @Test
    @DisplayName("체결이 없는 종목은 base 가격 그대로다")
    void 체결_없음() {
        assertThat(state.applyTick(SAMSUNG, 10_000L)).isEqualTo(10_000L);
        assertThat(state.impactOf(SAMSUNG)).isZero();
    }

    @Test
    @DisplayName("매수 30주·매도 10주 → 순매수 20주 → 다음 틱 가격 +1%")
    void 순매수_반영() {
        state.recordFill(SAMSUNG, OrderSide.BUY, 30);
        state.recordFill(SAMSUNG, OrderSide.SELL, 10);

        assertThat(state.applyTick(SAMSUNG, 10_000L)).isEqualTo(10_100L);
    }

    @Test
    @DisplayName("한 번 반영한 순매수량은 비워져, 다음 틱엔 감쇠만 일어난다(중복 반영 없음)")
    void 반영_후_초기화() {
        state.recordFill(SAMSUNG, OrderSide.BUY, 20);
        state.applyTick(SAMSUNG, 10_000L);                                  // +1%

        assertThat(state.applyTick(SAMSUNG, 10_000L)).isEqualTo(10_098L);   // 1% × 0.98
    }

    @Test
    @DisplayName("종목별로 따로 누적·반영된다")
    void 종목별_분리() {
        state.recordFill(SAMSUNG, OrderSide.BUY, 20);
        state.recordFill(KAKAO, OrderSide.SELL, 20);

        assertThat(state.applyTick(SAMSUNG, 10_000L)).isEqualTo(10_100L);
        assertThat(state.applyTick(KAKAO, 10_000L)).isEqualTo(9_900L);
    }

    @Test
    @DisplayName("체결 누적과 틱 반영이 동시에 일어나도 체결이 사라지거나 두 번 반영되지 않는다")
    void 동시_누적_반영() throws Exception {
        // 감쇠·상한이 없게 두면 임팩트 = 계수 × (지금까지 반영된 순매수 총합) 이 되어, 유실/중복을 합계로 검증할 수 있다.
        PriceImpactState noDecay = new PriceImpactState(new PriceImpactProperties(0.000001, 1.0, 1.0));
        int threads = 4;
        int fillsPerThread = 10_000;
        ExecutorService pool = Executors.newFixedThreadPool(threads + 1);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicBoolean running = new AtomicBoolean(true);

        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                start.await();
                for (int i = 0; i < fillsPerThread; i++) {
                    noDecay.recordFill(SAMSUNG, OrderSide.BUY, 1);
                }
                done.countDown();
                return null;
            });
        }
        pool.submit(() -> {                        // 엔진 틱 역할: 누적 도중 계속 꺼내 반영
            start.await();
            while (running.get()) {
                noDecay.applyTick(SAMSUNG, 1_000_000L);
            }
            return null;
        });

        start.countDown();
        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        running.set(false);
        pool.shutdown();
        assertThat(pool.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        noDecay.applyTick(SAMSUNG, 1_000_000L);    // 마지막 남은 누적분까지 반영

        long totalFills = (long) threads * fillsPerThread;   // 40,000
        assertThat(noDecay.impactOf(SAMSUNG)).isCloseTo(totalFills * 0.000001, within(1e-9));
    }
}
