package com.nhyh.joojoo.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 지정가 예약의 선점(락) 로직을 검증한다. 지갑·보유는 실제 엔티티를 쓰고 리포지토리만 목으로 둔다.
 */
@ExtendWith(MockitoExtension.class)
class LimitOrderWriterTest {

    private static final long USER_ID = 1L;
    private static final long STOCK_ID = 1L;
    private static final UUID ORDER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final long SNAPSHOT = 82_100L;

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private WalletRepository walletRepository;
    @Mock
    private HoldingRepository holdingRepository;

    @InjectMocks
    private LimitOrderWriter limitOrderWriter;

    private Order buyOrder(long quantity, long limitPrice) {
        return Order.acceptLimit(ORDER_ID, USER_ID, STOCK_ID, OrderSide.BUY,
                quantity, SNAPSHOT, limitPrice, Instant.now());
    }

    private Order sellOrder(long quantity) {
        return Order.acceptLimit(ORDER_ID, USER_ID, STOCK_ID, OrderSide.SELL,
                quantity, SNAPSHOT, 90_000L, Instant.now());
    }

    private Wallet walletWith(long balance) {
        Wallet wallet = Wallet.createEmpty(USER_ID);
        ReflectionTestUtils.setField(wallet, "balance", balance);
        return wallet;
    }

    @Test
    @DisplayName("예약 매수: 지정가×수량을 선점하고 주문을 저장한다")
    void 매수_선점_저장() {
        Wallet wallet = walletWith(1_000_000L);
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));

        limitOrderWriter.insertWithReservation(buyOrder(10L, 80_000L));

        assertThat(wallet.getReservedBalance()).isEqualTo(800_000L);   // 80,000 × 10
        assertThat(wallet.availableBalance()).isEqualTo(200_000L);
        then(orderRepository).should().saveAndFlush(any(Order.class));
    }

    @Test
    @DisplayName("예약 매수: 가용현금이 부족하면 INSUFFICIENT_BALANCE 로 거절하고 저장하지 않는다")
    void 매수_가용부족() {
        Wallet wallet = walletWith(500_000L);
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));

        assertThatThrownBy(() -> limitOrderWriter.insertWithReservation(buyOrder(10L, 80_000L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_BALANCE);

        assertThat(wallet.getReservedBalance()).isEqualTo(0L);
        then(orderRepository).should(never()).saveAndFlush(any(Order.class));
    }

    @Test
    @DisplayName("예약 매수: 지갑이 없으면 WALLET_NOT_FOUND 로 거절한다")
    void 매수_지갑없음() {
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> limitOrderWriter.insertWithReservation(buyOrder(10L, 80_000L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.WALLET_NOT_FOUND);

        then(orderRepository).should(never()).saveAndFlush(any(Order.class));
    }

    @Test
    @DisplayName("예약 매도: 보유 수량을 선점하고 주문을 저장한다")
    void 매도_선점_저장() {
        Holding holding = Holding.open(USER_ID, STOCK_ID, 50L, 70_000L);
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.of(holding));

        limitOrderWriter.insertWithReservation(sellOrder(30L));

        assertThat(holding.getReservedQuantity()).isEqualTo(30L);
        assertThat(holding.availableQuantity()).isEqualTo(20L);
        then(orderRepository).should().saveAndFlush(any(Order.class));
    }

    @Test
    @DisplayName("예약 매도: 가용수량이 부족하면 INSUFFICIENT_HOLDING 로 거절하고 저장하지 않는다")
    void 매도_가용부족() {
        Holding holding = Holding.open(USER_ID, STOCK_ID, 20L, 70_000L);
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.of(holding));

        assertThatThrownBy(() -> limitOrderWriter.insertWithReservation(sellOrder(30L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_HOLDING);

        assertThat(holding.getReservedQuantity()).isEqualTo(0L);
        then(orderRepository).should(never()).saveAndFlush(any(Order.class));
    }

    @Test
    @DisplayName("예약 매도: 보유가 아예 없으면 INSUFFICIENT_HOLDING 로 거절한다")
    void 매도_보유없음() {
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> limitOrderWriter.insertWithReservation(sellOrder(30L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_HOLDING);

        then(orderRepository).should(never()).saveAndFlush(any(Order.class));
    }
}
