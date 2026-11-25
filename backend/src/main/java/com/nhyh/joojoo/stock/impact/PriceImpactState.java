package com.nhyh.joojoo.stock.impact;

import com.nhyh.joojoo.order.entity.OrderSide;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 종목별 가격 임팩트 상태. 체결 컨슈머가 순매수량을 쌓고(쓰기), 시세 엔진이 매 틱 꺼내 가격에 반영한다(읽기·초기화).
 *
 * <p><b>스레드</b>: 누적은 Kafka 컨슈머 스레드, 반영은 스케줄러 스레드에서 일어나 서로 다른 스레드가 동시에 접근한다.
 * 누적량은 {@link AtomicLong#getAndSet}으로 "꺼내면서 0으로" 원자적으로 바꿔, 반영 도중 들어온 체결이 사라지거나
 * 두 틱에 중복 반영되지 않게 한다.
 *
 * <p><b>메모리 상태</b>: 리더 인스턴스 메모리에만 있고 재시작·리더 교체 시 0 에서 다시 시작한다. 임팩트는 약 2분이면
 * 거의 사라지는 값이라 유실돼도 가격이 원래 궤적으로 돌아올 뿐이다.
 */
@Component
@RequiredArgsConstructor
public class PriceImpactState {

    private final PriceImpactProperties properties;

    /** 다음 틱에 반영할 종목별 순매수량. */
    private final Map<Long, AtomicLong> pendingFlow = new ConcurrentHashMap<>();
    /** 종목별 현재 임팩트 비율. */
    private final Map<Long, Double> impact = new ConcurrentHashMap<>();

    /** 체결 1건을 누적한다. 매수는 +수량, 매도는 −수량. */
    public void recordFill(long stockId, OrderSide side, long quantity) {
        long signed = side == OrderSide.BUY ? quantity : -quantity;
        pendingFlow.computeIfAbsent(stockId, k -> new AtomicLong()).addAndGet(signed);
    }

    /**
     * 이번 틱의 순매수량을 꺼내(0으로 초기화) 임팩트를 갱신하고, base 가격에 적용한 최종 가격을 돌려준다.
     * 엔진이 종목마다 틱당 1번 호출한다.
     */
    public long applyTick(long stockId, long basePrice) {
        AtomicLong flow = pendingFlow.get(stockId);
        long netFlow = flow == null ? 0L : flow.getAndSet(0L);
        double next = PriceImpactCalculator.nextImpact(impact.getOrDefault(stockId, 0.0), netFlow, properties);
        impact.put(stockId, next);
        return PriceImpactCalculator.apply(basePrice, next);
    }

    /** 현재 임팩트 비율(조회·테스트용). 기록이 없으면 0. */
    public double impactOf(long stockId) {
        return impact.getOrDefault(stockId, 0.0);
    }
}
