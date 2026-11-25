package com.nhyh.joojoo.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LimitOrderLifecycleServiceTest {

    private static final long USER_ID = 1L;
    private static final long OTHER_USER = 999L;
    private static final long STOCK_ID = 1L;
    private static final UUID ORDER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final long PRICE = 82_100L;
    private static final long LIMIT_PRICE = 80_000L;
    private static final long QTY = 10L;

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private WalletRepository walletRepository;
    @Mock
    private HoldingRepository holdingRepository;

    @InjectMocks
    private LimitOrderLifecycleService lifecycleService;

    private Order pendingLimit(OrderSide side) {
        return Order.acceptLimit(ORDER_ID, USER_ID, STOCK_ID, side, QTY, PRICE, LIMIT_PRICE, Instant.now());
    }

    private Wallet walletWithReserved(long balance, long reserved) {
        Wallet wallet = Wallet.createEmpty(USER_ID);
        wallet.deposit(balance);
        wallet.reserve(reserved);
        return wallet;
    }

    // ---------- 취소 ----------

    @Test
    @DisplayName("취소(매수): 선점 현금을 해제하고 CANCELLED 로 전이한다")
    void 취소_매수_선점해제() {
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(pendingLimit(OrderSide.BUY)));
        Wallet wallet = walletWithReserved(1_000_000L, 800_000L);   // 80,000×10 선점
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));

        lifecycleService.cancel(USER_ID, ORDER_ID);

        assertThat(wallet.getReservedBalance()).isEqualTo(0L);
        assertThat(wallet.availableBalance()).isEqualTo(1_000_000L);
    }

    @Test
    @DisplayName("취소(매도): 선점 수량을 해제하고 CANCELLED 로 전이한다")
    void 취소_매도_선점해제() {
        Order order = pendingLimit(OrderSide.SELL);
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        Holding holding = Holding.open(USER_ID, STOCK_ID, 30L, 70_000L);
        holding.reserve(QTY);
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.of(holding));

        lifecycleService.cancel(USER_ID, ORDER_ID);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(holding.getReservedQuantity()).isEqualTo(0L);
        assertThat(holding.availableQuantity()).isEqualTo(30L);
    }

    @Test
    @DisplayName("취소: 다른 사용자의 주문이면 ORDER_FORBIDDEN")
    void 취소_권한없음() {
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(pendingLimit(OrderSide.BUY)));

        assertThatThrownBy(() -> lifecycleService.cancel(OTHER_USER, ORDER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.ORDER_FORBIDDEN);
        then(walletRepository).should(never()).findByUserIdForUpdate(anyLong());
    }

    @Test
    @DisplayName("취소: 주문이 없으면 ORDER_NOT_FOUND")
    void 취소_없는주문() {
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> lifecycleService.cancel(USER_ID, ORDER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.ORDER_NOT_FOUND);
    }

    @Test
    @DisplayName("취소: 이미 취소된 주문이면 멱등 no-op(선점 재해제 없음)")
    void 취소_멱등() {
        Order order = pendingLimit(OrderSide.BUY);
        order.markCancelled();
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));

        lifecycleService.cancel(USER_ID, ORDER_ID);   // 예외 없이 통과

        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        then(walletRepository).should(never()).findByUserIdForUpdate(anyLong());
    }

    @Test
    @DisplayName("취소: 이미 체결된(PENDING 아님) 주문이면 ORDER_NOT_CANCELLABLE")
    void 취소_불가상태() {
        Order order = pendingLimit(OrderSide.BUY);
        order.markFilled();
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));

        assertThatThrownBy(() -> lifecycleService.cancel(USER_ID, ORDER_ID))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.ORDER_NOT_CANCELLABLE);
    }

    // ---------- 만료 ----------

    @Test
    @DisplayName("만료(매수): 선점을 해제하고 EXPIRED 로 전이하며 소유자 userId 를 반환한다")
    void 만료_매수() {
        Order order = pendingLimit(OrderSide.BUY);
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        Wallet wallet = walletWithReserved(1_000_000L, 800_000L);
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));

        Long userId = lifecycleService.expire(ORDER_ID);

        assertThat(userId).isEqualTo(USER_ID);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.EXPIRED);
        assertThat(wallet.getReservedBalance()).isEqualTo(0L);
    }

    @Test
    @DisplayName("만료: 이미 PENDING 이 아니면 스킵하고 null 을 반환한다")
    void 만료_스킵() {
        Order order = pendingLimit(OrderSide.BUY);
        order.markFilled();
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));

        assertThat(lifecycleService.expire(ORDER_ID)).isNull();
        then(walletRepository).should(never()).findByUserIdForUpdate(anyLong());
    }

    @Test
    @DisplayName("만료·취소: 상태 확인 전에 주문 행을 락 조회한다(락 없는 findById 는 쓰지 않는다)")
    void 주문행_락조회() {
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.empty());

        lifecycleService.expire(ORDER_ID);
        assertThatThrownBy(() -> lifecycleService.cancel(USER_ID, ORDER_ID))
                .isInstanceOf(CustomException.class);

        then(orderRepository).should(times(2)).findByIdForUpdate(ORDER_ID);
        then(orderRepository).should(never()).findById(any());
    }

    // ---------- 탈퇴 시 일괄 취소 ----------

    @Test
    @DisplayName("일괄 취소: 대기 예약의 선점을 모두 해제하고 CANCELLED 로 전이하며 취소 건수를 반환한다")
    void 일괄취소_선점해제() {
        Order sell = Order.acceptLimit(UUID.randomUUID(), USER_ID, STOCK_ID, OrderSide.SELL, QTY, PRICE, LIMIT_PRICE, Instant.now());
        Order buy = pendingLimit(OrderSide.BUY);
        given(orderRepository.findByUserIdAndStatusForUpdate(USER_ID, OrderStatus.PENDING))
                .willReturn(List.of(sell, buy));
        Wallet wallet = walletWithReserved(1_000_000L, 800_000L);   // 매수 80,000×10 선점
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));
        Holding holding = Holding.open(USER_ID, STOCK_ID, QTY, PRICE);
        holding.reserve(QTY);                                        // 매도 10주 선점
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID)).willReturn(Optional.of(holding));

        int cancelled = lifecycleService.cancelAllPending(USER_ID);

        assertThat(cancelled).isEqualTo(2);
        assertThat(wallet.getReservedBalance()).isEqualTo(0L);
        assertThat(holding.getReservedQuantity()).isEqualTo(0L);
        assertThat(sell.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(buy.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    @DisplayName("일괄 취소: 주문을 먼저 모두 락한 뒤 지갑 → 보유 순으로 락한다(settle 과 동일한 락 순서)")
    void 일괄취소_락순서() {
        Order sell = Order.acceptLimit(UUID.randomUUID(), USER_ID, STOCK_ID, OrderSide.SELL, QTY, PRICE, LIMIT_PRICE, Instant.now());
        Order buy = pendingLimit(OrderSide.BUY);
        // 매도가 먼저 조회돼도 매수(지갑) 선점을 먼저 해제해야 한다.
        given(orderRepository.findByUserIdAndStatusForUpdate(USER_ID, OrderStatus.PENDING))
                .willReturn(List.of(sell, buy));
        given(walletRepository.findByUserIdForUpdate(USER_ID))
                .willReturn(Optional.of(walletWithReserved(1_000_000L, 800_000L)));
        Holding holding = Holding.open(USER_ID, STOCK_ID, QTY, PRICE);
        holding.reserve(QTY);
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID)).willReturn(Optional.of(holding));

        lifecycleService.cancelAllPending(USER_ID);

        InOrder lockOrder = inOrder(orderRepository, walletRepository, holdingRepository);
        lockOrder.verify(orderRepository).findByUserIdAndStatusForUpdate(USER_ID, OrderStatus.PENDING);
        lockOrder.verify(walletRepository).findByUserIdForUpdate(USER_ID);
        lockOrder.verify(holdingRepository).findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID);
    }

    @Test
    @DisplayName("일괄 취소: 대기 예약이 없으면 0 을 반환하고 지갑·보유를 조회하지 않는다")
    void 일괄취소_대기없음() {
        given(orderRepository.findByUserIdAndStatusForUpdate(USER_ID, OrderStatus.PENDING)).willReturn(List.of());

        assertThat(lifecycleService.cancelAllPending(USER_ID)).isZero();
        then(walletRepository).should(never()).findByUserIdForUpdate(anyLong());
        then(holdingRepository).should(never()).findByUserIdAndStockIdForUpdate(anyLong(), anyLong());
    }
}
