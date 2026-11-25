package com.nhyh.joojoo.order.service;

import com.nhyh.joojoo.order.dto.PendingOrderResponse;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.repository.OrderRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 예약 주문 조회. 현재는 사용자의 미체결 예약(PENDING) 목록을 제공한다. */
@Service
@RequiredArgsConstructor
public class LimitOrderQueryService {

    private final OrderRepository orderRepository;

    /** 사용자의 미체결 예약(PENDING) 목록을 최신순으로 반환한다. */
    @Transactional(readOnly = true)
    public List<PendingOrderResponse> pendingOrders(Long userId) {
        return orderRepository
                .findByUserIdAndStatusOrderByCreatedAtDesc(userId, OrderStatus.PENDING)
                .stream()
                .map(PendingOrderResponse::from)
                .toList();
    }
}
