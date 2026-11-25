package com.nhyh.joojoo.order.controller;

import com.nhyh.joojoo.domain.portfolio.messaging.PortfolioRealtimePublisher;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.response.ApiResponse;
import com.nhyh.joojoo.order.dto.OrderCreateRequest;
import com.nhyh.joojoo.order.dto.OrderCreateResponse;
import com.nhyh.joojoo.order.dto.PendingOrderResponse;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.service.LimitOrderLifecycleService;
import com.nhyh.joojoo.order.service.LimitOrderQueryService;
import com.nhyh.joojoo.order.service.OrderService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final LimitOrderLifecycleService limitOrderLifecycleService;
    private final LimitOrderQueryService limitOrderQueryService;
    private final PortfolioRealtimePublisher portfolioRealtimePublisher;

    /**
     * 매수/매도 시장가 주문을 접수한다. 체결 완료가 아닌 접수(ACCEPTED) 응답이며,
     * 실제 체결 결과는 이후 WebSocket 으로 비동기 전달된다.
     */
    @PostMapping
    public ResponseEntity<ApiResponse<OrderCreateResponse>> placeOrder(
            @RequestBody OrderCreateRequest request,
            @CurrentUserId Long userId) {

        OrderCreateResponse data = orderService.placeOrder(userId, request);

        // 지정가 예약(PENDING) 접수는 자금/수량을 선점해 매수 가능 금액이 즉시 바뀌므로, 최신 자산 현황을 push 해
        // 프론트의 미체결 목록·매수 가능 금액이 바로 갱신되게 한다(접수 트랜잭션 커밋 이후 발행).
        // 시장가(ACCEPTED)는 체결 시 FILLED 이벤트로 갱신되므로 여기서 push 하지 않는다.
        if (OrderStatus.PENDING.name().equals(data.status())) {
            portfolioRealtimePublisher.publish(userId);
        }

        return ResponseEntity
                .status(HttpStatus.ACCEPTED)
                .body(ApiResponse.success(HttpStatus.ACCEPTED.value(), "주문이 접수되었습니다.", data));
    }

    /** 내 미체결 예약(PENDING) 주문 목록을 최신순으로 조회한다. */
    @GetMapping("/pending")
    public ResponseEntity<ApiResponse<List<PendingOrderResponse>>> pendingOrders(
            @CurrentUserId Long userId) {

        List<PendingOrderResponse> data = limitOrderQueryService.pendingOrders(userId);

        return ResponseEntity.ok(ApiResponse.success(HttpStatus.OK.value(), "미체결 예약 주문 목록입니다.", data));
    }

    /**
     * 지정가 예약(PENDING) 주문을 취소한다. 선점된 자금/수량을 해제한 뒤, 취소로 가용값이 바뀌었으므로
     * 최신 자산 현황을 push 한다. (취소 트랜잭션 커밋 이후 발행)
     */
    @DeleteMapping("/{orderId}")
    public ResponseEntity<ApiResponse<Void>> cancelOrder(
            @PathVariable UUID orderId,
            @CurrentUserId Long userId) {

        limitOrderLifecycleService.cancel(userId, orderId);
        portfolioRealtimePublisher.publish(userId);

        return ResponseEntity.ok(ApiResponse.success(HttpStatus.OK.value(), "예약 주문이 취소되었습니다.", null));
    }
}
