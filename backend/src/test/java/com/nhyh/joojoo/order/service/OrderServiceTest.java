package com.nhyh.joojoo.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.dto.OrderCreateRequest;
import com.nhyh.joojoo.order.dto.OrderCreateResponse;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.metrics.OrderMetrics;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.stock.entity.Holding;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import com.nhyh.joojoo.stock.service.GameQuote;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private static final long USER_ID = 1L;
    private static final long STOCK_ID = 1L;
    private static final String ORDER_ID_STR = "550e8400-e29b-41d4-a716-446655440000";
    private static final UUID ORDER_ID = UUID.fromString(ORDER_ID_STR);
    private static final long PRICE = 82_100L;

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderWriter orderWriter;
    @Mock
    private LimitOrderWriter limitOrderWriter;
    @Mock
    private StockRepository stockRepository;
    @Mock
    private HoldingRepository holdingRepository;
    @Mock
    private WalletRepository walletRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private GameQuoteService gameQuoteService;
    @Mock
    private GameClock gameClock;
    @Mock
    private OrderMetrics orderMetrics;

    @InjectMocks
    private OrderService orderService;

    // ---------- helpers ----------

    private User activeUser() {
        User user = User.createPending();
        ReflectionTestUtils.setField(user, "status", UserStatus.ACTIVE);
        return user;
    }

    private Wallet walletWith(long balance) {
        Wallet wallet = Wallet.createEmpty(USER_ID);
        ReflectionTestUtils.setField(wallet, "balance", balance);
        return wallet;
    }

    private Holding holdingWith(long quantity) {
        return Holding.builder()
                .userId(USER_ID).stockId(STOCK_ID)
                .quantity(quantity).averagePrice(1L)
                .build();
    }

    private Optional<GameQuote> quote(long price) {
        return Optional.of(new GameQuote(price, price, price, price, 0L, null));
    }

    private OrderCreateRequest request(String side, Long quantity) {
        return new OrderCreateRequest(ORDER_ID_STR, STOCK_ID, null, side, quantity, null);
    }

    private void givenActiveUserAndNoExistingOrder() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(orderRepository.findById(ORDER_ID)).willReturn(Optional.empty());
    }

    // ---------- 정상 접수 ----------

    @Test
    @DisplayName("매수: 잔액이 충분하면 ACCEPTED 로 접수되고 주문이 저장된다")
    void 매수_접수_성공() {
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(walletWith(1_000_000L)));

        OrderCreateResponse response = orderService.placeOrder(USER_ID, request("BUY", 10L));

        assertThat(response.orderId()).isEqualTo(ORDER_ID_STR);
        assertThat(response.status()).isEqualTo("ACCEPTED");
        then(orderWriter).should().insert(any(Order.class));
    }

    @Test
    @DisplayName("매도: 보유 수량이 충분하면 ACCEPTED 로 접수된다")
    void 매도_접수_성공() {
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(holdingRepository.findByUserIdAndStockId(USER_ID, STOCK_ID))
                .willReturn(Optional.of(holdingWith(10L)));

        OrderCreateResponse response = orderService.placeOrder(USER_ID, request("SELL", 5L));

        assertThat(response.status()).isEqualTo("ACCEPTED");
        then(orderWriter).should().insert(any(Order.class));
    }

    @Test
    @DisplayName("side 는 소문자로 와도 대문자로 해석되어 접수된다")
    void 소문자_side_허용() {
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(walletWith(1_000_000L)));

        OrderCreateResponse response = orderService.placeOrder(USER_ID, request("buy", 10L));

        assertThat(response.status()).isEqualTo("ACCEPTED");
    }

    // ---------- 형식 검증 (400) ----------

    @Test
    @DisplayName("orderId 가 UUID 형식이 아니면 INVALID_ORDER_ID 예외가 발생한다")
    void 잘못된_orderId() {
        OrderCreateRequest req = new OrderCreateRequest("not-a-uuid", STOCK_ID, null, "BUY", 10L, null);

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, req))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_ORDER_ID);
    }

    @Test
    @DisplayName("지원하지 않는 side 면 INVALID_SIDE 예외가 발생한다")
    void 잘못된_side() {
        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("HOLD", 10L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_SIDE);
    }

    @Test
    @DisplayName("수량이 null·0·음수면 INVALID_QUANTITY 예외가 발생한다")
    void 잘못된_수량() {
        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", null)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_QUANTITY);

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", 0L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_QUANTITY);
    }

    // ---------- 권한 / 존재 검증 ----------

    @Test
    @DisplayName("온보딩을 완료하지 않은 사용자면 USER_NOT_ACTIVE 예외가 발생한다")
    void 비활성_사용자() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(User.createPending()));

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", 10L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);
    }

    @Test
    @DisplayName("존재하지 않는 종목이면 STOCK_NOT_FOUND 예외가 발생한다")
    void 없는_종목() {
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(false);

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", 10L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.STOCK_NOT_FOUND);
    }

    // ---------- 잔액 / 보유수량 검증 (409) ----------

    @Test
    @DisplayName("매수 잔액이 부족하면 INSUFFICIENT_BALANCE 예외가 발생한다")
    void 잔액_부족() {
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(walletWith(500_000L)));

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", 10L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_BALANCE);

        then(orderWriter).should(never()).insert(any());
    }

    @Test
    @DisplayName("매도 보유 수량이 부족하면 INSUFFICIENT_HOLDING 예외가 발생한다")
    void 보유수량_부족() {
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(holdingRepository.findByUserIdAndStockId(USER_ID, STOCK_ID))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("SELL", 5L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_HOLDING);

        then(orderWriter).should(never()).insert(any());
    }

    // ---------- 멱등성 (선조회) ----------

    @Test
    @DisplayName("동일 orderId·동일 내용 재요청이면 기존 주문 상태를 반환하고 새로 저장하지 않는다")
    void 멱등_동일요청_기존반환() {
        Order existing = Order.accept(ORDER_ID, USER_ID, STOCK_ID, OrderSide.BUY, 10L, PRICE);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(orderRepository.findById(ORDER_ID)).willReturn(Optional.of(existing));

        OrderCreateResponse response = orderService.placeOrder(USER_ID, request("BUY", 10L));

        assertThat(response.orderId()).isEqualTo(ORDER_ID_STR);
        assertThat(response.status()).isEqualTo("ACCEPTED");
        then(orderWriter).should(never()).insert(any());
    }

    @Test
    @DisplayName("동일 orderId 인데 주문 내용이 다르면 ORDER_ID_CONFLICT 예외가 발생한다")
    void 멱등_내용상이_충돌() {
        Order existing = Order.accept(ORDER_ID, USER_ID, STOCK_ID, OrderSide.BUY, 30L, PRICE);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(orderRepository.findById(ORDER_ID)).willReturn(Optional.of(existing));

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", 10L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.ORDER_ID_CONFLICT);

        then(orderWriter).should(never()).insert(any());
    }

    // ---------- 동시성 (저장 시 PK 충돌 → 수렴) ----------

    @Test
    @DisplayName("동시 저장으로 PK 충돌 시 재조회하여 동일 내용이면 기존 주문을 반환한다")
    void 동시저장_충돌_기존수렴() {
        Order concurrent = Order.accept(ORDER_ID, USER_ID, STOCK_ID, OrderSide.BUY, 10L, PRICE);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        // 1차 조회: 없음(선조회 통과) → 2차 조회(catch): 상대 스레드가 커밋한 주문
        given(orderRepository.findById(ORDER_ID))
                .willReturn(Optional.empty(), Optional.of(concurrent));
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(walletWith(1_000_000L)));
        willThrow(new DataIntegrityViolationException("duplicate order_id"))
                .given(orderWriter).insert(any(Order.class));

        OrderCreateResponse response = orderService.placeOrder(USER_ID, request("BUY", 10L));

        assertThat(response.orderId()).isEqualTo(ORDER_ID_STR);
        assertThat(response.status()).isEqualTo("ACCEPTED");
    }

    @Test
    @DisplayName("동시 저장 충돌 후 재조회에도 주문이 없으면 ORDER_ID_CONFLICT 예외가 발생한다")
    void 동시저장_충돌_재조회실패() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(orderRepository.findById(ORDER_ID))
                .willReturn(Optional.empty(), Optional.empty());
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(walletWith(1_000_000L)));
        willThrow(new DataIntegrityViolationException("duplicate order_id"))
                .given(orderWriter).insert(any(Order.class));

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", 10L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.ORDER_ID_CONFLICT);
    }

    // ---------- 지정가 예약(LIMIT) 접수 ----------

    private OrderCreateRequest limitRequest(String side, Long quantity, Long limitPrice) {
        return new OrderCreateRequest(ORDER_ID_STR, STOCK_ID, "LIMIT", side, quantity, limitPrice);
    }

    @Test
    @DisplayName("지정가 매수: 장중이면 PENDING 으로 접수되고, 선점 라이터로 저장되며 즉시 체결 이벤트는 발행하지 않는다")
    void 지정가_접수_PENDING() {
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameClock.isOpen()).willReturn(true);
        given(gameClock.currentSessionClose()).willReturn(ZonedDateTime.now());
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));

        OrderCreateResponse response = orderService.placeOrder(USER_ID, limitRequest("BUY", 10L, 80_000L));

        assertThat(response.status()).isEqualTo("PENDING");
        then(limitOrderWriter).should().insertWithReservation(any(Order.class));
        then(orderWriter).should(never()).insert(any(Order.class));   // 즉시 체결 파이프라인 안 탐
    }

    @Test
    @DisplayName("지정가인데 지정가가 null·0 이하면 INVALID_LIMIT_PRICE 예외가 발생한다")
    void 지정가_잘못된_가격() {
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, limitRequest("BUY", 10L, null)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_LIMIT_PRICE);
    }

    @Test
    @DisplayName("지원하지 않는 주문 유형이면 INVALID_ORDER_TYPE 예외가 발생한다")
    void 잘못된_주문유형() {
        OrderCreateRequest req = new OrderCreateRequest(ORDER_ID_STR, STOCK_ID, "STOP", "BUY", 10L, 80_000L);

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, req))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_ORDER_TYPE);
    }

    @Test
    @DisplayName("장이 닫혀 있으면 지정가 예약은 MARKET_CLOSED 로 거부된다")
    void 지정가_폐장_거부() {
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameClock.isOpen()).willReturn(false);

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, limitRequest("BUY", 10L, 80_000L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.MARKET_CLOSED);
    }

    // ---------- 시장가 가용값 정합화 (예약분 보호) ----------

    @Test
    @DisplayName("시장가 매수: 총잔액은 충분해도 예약분 제외 가용현금이 부족하면 INSUFFICIENT_BALANCE 로 거부된다")
    void 시장가_가용현금_부족() {
        Wallet wallet = walletWith(1_000_000L);
        wallet.reserve(950_000L);   // 가용현금 50,000 (예약 950,000)
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(wallet));

        // 필요액 = 82,100 × 10 = 821,000 > 가용 50,000 (옛 canAfford 기준이면 총잔액 100만으로 통과했을 값)
        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", 10L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_BALANCE);
    }

    @Test
    @DisplayName("시장가 매도: 보유는 충분해도 예약분 제외 가용수량이 부족하면 INSUFFICIENT_HOLDING 로 거부된다")
    void 시장가_가용수량_부족() {
        Holding holding = holdingWith(10L);
        holding.reserve(8L);   // 가용수량 2 (예약 8)
        givenActiveUserAndNoExistingOrder();
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(holdingRepository.findByUserIdAndStockId(USER_ID, STOCK_ID))
                .willReturn(Optional.of(holding));

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("SELL", 5L)))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.INSUFFICIENT_HOLDING);
    }
}
