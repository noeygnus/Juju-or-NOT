package com.nhyh.joojoo.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.entity.OrderStatus;
import com.nhyh.joojoo.order.entity.RejectReason;
import com.nhyh.joojoo.order.entity.Trade;
import com.nhyh.joojoo.order.messaging.OrderFilledOutboxWriter;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.order.repository.TradeRepository;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.service.GameQuote;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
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
class OrderSettlementServiceTest {

    private static final long USER_ID = 1L;
    private static final long STOCK_ID = 1L;
    private static final UUID ORDER_ID = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
    private static final long PRICE = 82_100L;
    private static final long QTY = 10L;
    private static final ZonedDateTime NOW =
            OffsetDateTime.parse("2026-09-03T14:32:01+09:00").toZonedDateTime();

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private TradeRepository tradeRepository;
    @Mock
    private WalletRepository walletRepository;
    @Mock
    private HoldingRepository holdingRepository;
    @Mock
    private GameQuoteService gameQuoteService;
    @Mock
    private GameClock gameClock;
    @Mock
    private OrderFilledOutboxWriter orderFilledOutboxWriter;

    @InjectMocks
    private OrderSettlementService settlementService;

    private Order acceptedOrder(OrderSide side) {
        return Order.accept(ORDER_ID, USER_ID, STOCK_ID, side, QTY, PRICE);
    }

    private Wallet walletWith(long balance) {
        Wallet wallet = Wallet.createEmpty(USER_ID);
        wallet.deposit(balance);
        return wallet;
    }

    private Optional<GameQuote> quote(long price) {
        return Optional.of(new GameQuote(price, price, price, price, 0L, null));
    }

    /** 매수·매도 모두 지갑 → 보유 순으로 락을 잡아야 한다(경로 간 순서가 다르면 교착). */
    private void assertLockOrderWalletThenHolding() {
        InOrder lockOrder = inOrder(walletRepository, holdingRepository);
        lockOrder.verify(walletRepository).findByUserIdForUpdate(USER_ID);
        lockOrder.verify(holdingRepository).findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID);
    }

    // ---------- FILLED ----------

    @Test
    @DisplayName("매수 체결: 잔액 차감·신규 보유 개시 후 FILLED")
    void 매수_체결_신규보유() {
        Order order = acceptedOrder(OrderSide.BUY);
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(gameClock.now()).willReturn(NOW);
        Wallet wallet = walletWith(1_000_000L);
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.empty());

        SettlementOutcome outcome = settlementService.settle(ORDER_ID);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(wallet.getBalance()).isEqualTo(1_000_000L - PRICE * QTY);  // 179,000
        then(holdingRepository).should().save(any(Holding.class));
        then(tradeRepository).should().save(any(Trade.class));
        assertThat(outcome.userId()).isEqualTo(USER_ID);
        assertThat(outcome.event().status()).isEqualTo(OrderStatus.FILLED);
        assertThat(outcome.event().executedPrice()).isEqualTo(PRICE);
        assertThat(outcome.event().executedAt()).isEqualTo(NOW.toOffsetDateTime());
        assertLockOrderWalletThenHolding();
        // 체결과 같은 트랜잭션에서 체결가·체결 시각으로 ORDER_FILLED 를 기록한다(가격 임팩트 입력).
        then(orderFilledOutboxWriter).should().record(order, PRICE, NOW.toInstant());
    }

    @Test
    @DisplayName("매수 체결: 기존 보유가 있으면 수량·평단가가 갱신된다")
    void 매수_체결_기존보유_증가() {
        Order order = acceptedOrder(OrderSide.BUY);
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(gameClock.now()).willReturn(NOW);
        given(walletRepository.findByUserIdForUpdate(USER_ID))
                .willReturn(Optional.of(walletWith(1_000_000L)));
        Holding holding = Holding.open(USER_ID, STOCK_ID, 10L, 80_000L);
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.of(holding));

        settlementService.settle(ORDER_ID);

        assertThat(holding.getQuantity()).isEqualTo(20L);            // 10 + 10
        assertThat(holding.getAveragePrice()).isEqualTo(81_050L);    // (10*80000 + 10*82100)/20
        then(holdingRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("매도 체결: 보유 차감·매도대금 적립 후 FILLED")
    void 매도_체결() {
        Order order = acceptedOrder(OrderSide.SELL);
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(gameClock.now()).willReturn(NOW);
        Holding holding = Holding.open(USER_ID, STOCK_ID, 30L, 80_000L);
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.of(holding));
        Wallet wallet = walletWith(0L);
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));

        SettlementOutcome outcome = settlementService.settle(ORDER_ID);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(holding.getQuantity()).isEqualTo(20L);           // 30 - 10
        assertThat(wallet.getBalance()).isEqualTo(PRICE * QTY);     // 821,000
        then(tradeRepository).should().save(any(Trade.class));
        assertThat(outcome.event().status()).isEqualTo(OrderStatus.FILLED);
        assertLockOrderWalletThenHolding();
    }

    @Test
    @DisplayName("매도 체결: 지갑이 없으면 체결 확정 후 빈 지갑을 만들어 대금을 적립한다")
    void 매도_체결_지갑없음_생성() {
        Order order = acceptedOrder(OrderSide.SELL);
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(gameClock.now()).willReturn(NOW);
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.empty());
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.of(Holding.open(USER_ID, STOCK_ID, 30L, 80_000L)));
        given(walletRepository.save(any(Wallet.class))).willAnswer(inv -> inv.getArgument(0));

        settlementService.settle(ORDER_ID);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        then(walletRepository).should().save(any(Wallet.class));
        assertLockOrderWalletThenHolding();
    }

    // ---------- REJECTED ----------

    @Test
    @DisplayName("매수 체결: 잔액 부족이면 REJECTED(INSUFFICIENT_BALANCE)")
    void 매수_잔액부족_거절() {
        Order order = acceptedOrder(OrderSide.BUY);
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(gameClock.now()).willReturn(NOW);
        given(walletRepository.findByUserIdForUpdate(USER_ID))
                .willReturn(Optional.of(walletWith(100_000L)));   // 821,000 필요, 부족

        SettlementOutcome outcome = settlementService.settle(ORDER_ID);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(outcome.event().status()).isEqualTo(OrderStatus.REJECTED);
        assertThat(outcome.event().reason()).isEqualTo(RejectReason.INSUFFICIENT_BALANCE);
        assertThat(order.getRejectReason()).isEqualTo(RejectReason.INSUFFICIENT_BALANCE);
        then(tradeRepository).should(never()).save(any());
        then(orderFilledOutboxWriter).should(never()).record(any(), anyLong(), any());   // 거절은 가격에 영향 없음
    }

    @Test
    @DisplayName("매도 체결: 보유 부족이면 REJECTED(INSUFFICIENT_HOLDING)")
    void 매도_보유부족_거절() {
        Order order = acceptedOrder(OrderSide.SELL);
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(gameClock.now()).willReturn(NOW);
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.empty());

        SettlementOutcome outcome = settlementService.settle(ORDER_ID);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(outcome.event().reason()).isEqualTo(RejectReason.INSUFFICIENT_HOLDING);
        assertThat(order.getRejectReason()).isEqualTo(RejectReason.INSUFFICIENT_HOLDING);
        then(tradeRepository).should(never()).save(any());
        then(walletRepository).should(never()).save(any());    // 거절 경로에선 빈 지갑을 만들지 않는다
        assertLockOrderWalletThenHolding();
    }

    @Test
    @DisplayName("현재가를 조회할 수 없으면 REJECTED(MARKET_DATA_UNAVAILABLE)")
    void 시세없음_거절() {
        Order order = acceptedOrder(OrderSide.BUY);
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(Optional.empty());

        SettlementOutcome outcome = settlementService.settle(ORDER_ID);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.REJECTED);
        assertThat(outcome.event().reason()).isEqualTo(RejectReason.MARKET_DATA_UNAVAILABLE);
        assertThat(order.getRejectReason()).isEqualTo(RejectReason.MARKET_DATA_UNAVAILABLE);
        then(tradeRepository).should(never()).save(any());
    }

    // ---------- 스킵(중복 체결 방지) ----------

    @Test
    @DisplayName("주문이 없으면 null 을 반환한다")
    void 주문없음_스킵() {
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.empty());

        assertThat(settlementService.settle(ORDER_ID)).isNull();
    }

    @Test
    @DisplayName("이미 체결(ACCEPTED 아님)된 주문이면 null 을 반환한다")
    void 이미체결_스킵() {
        Order order = acceptedOrder(OrderSide.BUY);
        order.markFilled();
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));

        assertThat(settlementService.settle(ORDER_ID)).isNull();
        then(tradeRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("지정가: 만료가 먼저 전이했으면(락 획득 후 EXPIRED) 체결하지 않고 지갑·보유도 건드리지 않는다")
    void 지정가_만료선점_스킵() {
        Order order = limitOrder(OrderSide.BUY, PRICE);
        order.markExpired();
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));

        assertThat(settlementService.settle(ORDER_ID)).isNull();
        then(walletRepository).shouldHaveNoInteractions();
        then(holdingRepository).shouldHaveNoInteractions();
        then(tradeRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("상태 확인 전에 주문 행을 락 조회한다(락 없는 findById 는 쓰지 않는다)")
    void 주문행_락조회() {
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.empty());

        settlementService.settle(ORDER_ID);

        then(orderRepository).should().findByIdForUpdate(ORDER_ID);
        then(orderRepository).should(never()).findById(any());
    }

    // ---------- 지정가 예약(PENDING) 체결 ----------

    private Order limitOrder(OrderSide side, long limitPrice) {
        return Order.acceptLimit(ORDER_ID, USER_ID, STOCK_ID, side, QTY, PRICE, limitPrice, NOW.toInstant());
    }

    @Test
    @DisplayName("지정가 매수 체결: 현재가로 차감하고 선점을 해제해 차액이 가용으로 환원된다")
    void 지정가_매수_체결_차액환원() {
        Order order = limitOrder(OrderSide.BUY, 90_000L);            // 지정가 90,000, 현재가 82,100 → crossing
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(gameClock.now()).willReturn(NOW);
        Wallet wallet = walletWith(1_000_000L);
        wallet.reserve(900_000L);                                    // 접수 때 90,000×10 선점
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.empty());

        SettlementOutcome outcome = settlementService.settle(ORDER_ID);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(wallet.getBalance()).isEqualTo(179_000L);        // 1,000,000 - 82,100×10
        assertThat(wallet.getReservedBalance()).isEqualTo(0L);      // 선점 해제
        assertThat(wallet.availableBalance()).isEqualTo(179_000L);  // 차액 79,000 환원
        assertThat(outcome.event().executedPrice()).isEqualTo(PRICE);
        assertLockOrderWalletThenHolding();
        // 지정가 체결도 같은 경로로 기록된다(체결가는 지정가가 아니라 실제 현재가).
        then(orderFilledOutboxWriter).should().record(order, PRICE, NOW.toInstant());
    }

    @Test
    @DisplayName("지정가 매도 체결: 보유를 차감하고 선점을 해제한 뒤 대금을 적립한다")
    void 지정가_매도_체결() {
        Order order = limitOrder(OrderSide.SELL, 80_000L);          // 지정가 80,000, 현재가 82,100 → crossing
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(gameClock.now()).willReturn(NOW);
        Holding holding = Holding.open(USER_ID, STOCK_ID, 30L, 70_000L);
        holding.reserve(10L);                                       // 접수 때 10주 선점
        given(holdingRepository.findByUserIdAndStockIdForUpdate(USER_ID, STOCK_ID))
                .willReturn(Optional.of(holding));
        Wallet wallet = walletWith(0L);
        given(walletRepository.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(wallet));

        settlementService.settle(ORDER_ID);

        assertThat(order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(holding.getQuantity()).isEqualTo(20L);           // 30 - 10
        assertThat(holding.getReservedQuantity()).isEqualTo(0L);    // 선점 해제
        assertThat(wallet.getBalance()).isEqualTo(PRICE * QTY);     // 821,000
        assertLockOrderWalletThenHolding();
    }

    @Test
    @DisplayName("지정가 매수: 현재가가 지정가보다 높으면(crossing 미충족) 체결하지 않고 대기(PENDING)를 유지한다")
    void 지정가_매수_미충족_대기() {
        Order order = limitOrder(OrderSide.BUY, 80_000L);          // 지정가 80,000 < 현재가 82,100 → 미충족
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));

        SettlementOutcome outcome = settlementService.settle(ORDER_ID);

        assertThat(outcome).isNull();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        then(tradeRepository).should(never()).save(any());
        then(orderFilledOutboxWriter).should(never()).record(any(), anyLong(), any());   // 대기 유지 = 체결 아님
    }

    @Test
    @DisplayName("지정가 매도: 현재가가 지정가보다 낮으면(crossing 미충족) 체결하지 않고 대기를 유지한다")
    void 지정가_매도_미충족_대기() {
        Order order = limitOrder(OrderSide.SELL, 90_000L);         // 지정가 90,000 > 현재가 82,100 → 미충족
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));

        SettlementOutcome outcome = settlementService.settle(ORDER_ID);

        assertThat(outcome).isNull();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        then(tradeRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("지정가: 현재가를 못 읽으면 거절이 아니라 대기(PENDING)를 유지한다")
    void 지정가_시세없음_대기() {
        Order order = limitOrder(OrderSide.BUY, 90_000L);
        given(orderRepository.findByIdForUpdate(ORDER_ID)).willReturn(Optional.of(order));
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(Optional.empty());

        SettlementOutcome outcome = settlementService.settle(ORDER_ID);

        assertThat(outcome).isNull();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
        then(tradeRepository).should(never()).save(any());
    }
}
