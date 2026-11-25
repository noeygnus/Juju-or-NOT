package com.nhyh.joojoo.stock.engine;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 시세 엔진의 인메모리 상태(종목별 노이즈 + 진행 중 1분봉 집계)를 보관하고,
 * 진행 중 1분봉을 LivePriceProvider로 노출한다.
 * 스케줄러 스레드(기록)와 요청 스레드(조회)가 함께 접근하므로 종목별로 동기화한다.
 */
@Component
public class EngineState implements LivePriceProvider {

    private final ConcurrentMap<Long, StockState> states = new ConcurrentHashMap<>();

    /**
     * 한 틱의 가격/거래량을 현재 1분봉에 반영한다.
     * 분이 바뀌면 직전에 완성된 1분봉을 반환한다(C4가 저장). 아니면 empty.
     */
    public Optional<CompletedMinute> recordTick(long stockId, Instant minuteStart, long price, long volumeDelta) {
        StockState s = states.computeIfAbsent(stockId, k -> new StockState());
        synchronized (s) {
            Optional<CompletedMinute> completed = Optional.empty();
            if (s.current == null || !s.current.minuteStart.equals(minuteStart)) {
                if (s.current != null) {
                    completed = Optional.of(s.current.toCompleted(stockId));
                }
                s.current = new MinuteBar(minuteStart, price, volumeDelta);
            } else {
                s.current.update(price, volumeDelta);
            }
            return completed;
        }
    }

    public double noise(long stockId) {
        StockState s = states.computeIfAbsent(stockId, k -> new StockState());
        synchronized (s) {
            return s.noise;
        }
    }

    public void setNoise(long stockId, double noise) {
        StockState s = states.computeIfAbsent(stockId, k -> new StockState());
        synchronized (s) {
            s.noise = noise;
        }
    }

    @Override
    public Optional<Ohlcv> currentMinuteBar(long stockId) {
        StockState s = states.get(stockId);
        if (s == null) {
            return Optional.empty();
        }
        synchronized (s) {
            return s.current == null ? Optional.empty() : Optional.of(s.current.toOhlcv());
        }
    }

    /** 종목별 상태: 노이즈 + 진행 중 1분봉. */
    private static final class StockState {
        private double noise;
        private MinuteBar current;
    }

    /** 진행 중 1분봉 집계(가변). */
    private static final class MinuteBar {
        private final Instant minuteStart;
        private final long open;
        private long high;
        private long low;
        private long close;
        private long volume;

        private MinuteBar(Instant minuteStart, long price, long volumeDelta) {
            this.minuteStart = minuteStart;
            this.open = price;
            this.high = price;
            this.low = price;
            this.close = price;
            this.volume = volumeDelta;
        }

        private void update(long price, long volumeDelta) {
            this.high = Math.max(high, price);
            this.low = Math.min(low, price);
            this.close = price;
            this.volume += volumeDelta;
        }

        private Ohlcv toOhlcv() {
            return new Ohlcv(open, high, low, close, volume);
        }

        private CompletedMinute toCompleted(long stockId) {
            return new CompletedMinute(stockId, minuteStart, toOhlcv());
        }
    }
}
