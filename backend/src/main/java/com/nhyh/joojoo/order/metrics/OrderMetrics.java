package com.nhyh.joojoo.order.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 주문 접수 파이프라인의 운영 지표(카운터)를 한곳에서 관리한다.
 *
 * <p>정합성(중복 방지) 자체는 DB 기반 테스트로 증명하고, 이 지표는 <b>운영 중 중복/실패가
 * 실제로 얼마나 발생하는지 관찰</b>하는 용도다.
 *
 * <p>Micrometer 는 카운터 이름 뒤에 {@code _total} 을 자동으로 붙이므로, base 이름으로 등록한다.
 * <ul>
 *   <li>{@code order.requests}  → {@code order_requests_total}</li>
 *   <li>{@code order.success}   → {@code order_success_total}</li>
 *   <li>{@code order.duplicate} → {@code order_duplicate_total}</li>
 *   <li>{@code order.failure}   → {@code order_failure_total{outcome="rejected"|"error"}}</li>
 * </ul>
 * 불변식: {@code requests_total = success_total + duplicate_total + failure_total(전체 outcome 합)}.
 *
 * <p>failure 는 outcome 태그로 나눈다. 대부분은 예상된 4xx 거부(잔액부족 등)라 정상 신호이고
 * ({@code outcome="rejected"}), 예상치 못한 5xx 만 장애 신호({@code outcome="error"})라
 * 알림 대상이다.
 */
@Component
public class OrderMetrics {

    private final Counter requested;
    private final Counter success;
    private final Counter duplicate;
    private final Counter rejected;
    private final Counter error;

    public OrderMetrics(MeterRegistry registry) {
        this.requested = Counter.builder("order.requests")
                .description("접수 시도된 전체 주문 요청 수")
                .register(registry);
        this.success = Counter.builder("order.success")
                .description("신규로 접수(ACCEPTED)된 주문 수")
                .register(registry);
        this.duplicate = Counter.builder("order.duplicate")
                .description("멱등 키 재요청으로 기존 주문을 그대로 반환한 수")
                .register(registry);
        this.rejected = Counter.builder("order.failure")
                .tag("outcome", "rejected")
                .description("검증 실패 등 예상된 4xx 거부 수(정상 신호)")
                .register(registry);
        this.error = Counter.builder("order.failure")
                .tag("outcome", "error")
                .description("예상치 못한 5xx 서버 오류 수(알림 대상)")
                .register(registry);
    }

    /** 주문 접수 시도(placeOrder 진입 시 1회). */
    public void requested() {
        requested.increment();
    }

    /** 신규 주문 접수 성공. */
    public void success() {
        success.increment();
    }

    /** 멱등 재요청으로 기존 주문을 반환. */
    public void duplicate() {
        duplicate.increment();
    }

    /** 접수 실패. 5xx 는 장애(error), 그 외는 예상된 거부(rejected)로 분류한다. */
    public void failed(HttpStatus status) {
        if (status.is5xxServerError()) {
            error.increment();
        } else {
            rejected.increment();
        }
    }
}
