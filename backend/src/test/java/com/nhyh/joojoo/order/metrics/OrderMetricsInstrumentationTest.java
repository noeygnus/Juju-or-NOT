package com.nhyh.joojoo.order.metrics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;

import com.nhyh.joojoo.domain.user.entity.User;
import com.nhyh.joojoo.domain.user.entity.UserStatus;
import com.nhyh.joojoo.domain.user.repository.UserRepository;
import com.nhyh.joojoo.domain.wallet.entity.Wallet;
import com.nhyh.joojoo.domain.wallet.repository.WalletRepository;
import com.nhyh.joojoo.order.dto.OrderCreateRequest;
import com.nhyh.joojoo.order.entity.Order;
import com.nhyh.joojoo.order.entity.OrderSide;
import com.nhyh.joojoo.order.repository.OrderRepository;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.order.service.LimitOrderWriter;
import com.nhyh.joojoo.order.service.OrderService;
import com.nhyh.joojoo.order.service.OrderWriter;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import com.nhyh.joojoo.stock.repository.StockRepository;
import com.nhyh.joojoo.stock.service.GameQuote;
import com.nhyh.joojoo.stock.service.GameQuoteService;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 주문 접수 지표 계측 검증.
 *
 * <p>정합성(중복 방지)은 {@code OrderServiceTest}가 증명하고, 여기서는 <b>각 경로가 어떤 카운터를
 * 정확히 1회 올리는지</b>와 불변식 {@code requests = success + duplicate + failure} 를 검증한다.
 * 실제 {@link OrderMetrics}에 {@link SimpleMeterRegistry}를 물려 값 변화를 직접 읽는다.
 * (Prometheus 로 노출될 땐 이름 뒤에 {@code _total}이 붙지만, 레지스트리에는 base 이름으로 등록된다.)
 */
@ExtendWith(MockitoExtension.class)
class OrderMetricsInstrumentationTest {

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

    private MeterRegistry registry;
    private OrderService orderService;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        OrderMetrics orderMetrics = new OrderMetrics(registry);
        orderService = new OrderService(
                orderRepository, orderWriter, limitOrderWriter, stockRepository, holdingRepository,
                walletRepository, userRepository, gameQuoteService, gameClock, orderMetrics);
    }

    // ---------- helpers ----------

    private double counter(String name, String... tags) {
        return registry.get(name).tags(tags).counter().count();
    }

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

    private Optional<GameQuote> quote(long price) {
        return Optional.of(new GameQuote(price, price, price, price, 0L, null));
    }

    private OrderCreateRequest request(String side, Long quantity) {
        return new OrderCreateRequest(ORDER_ID_STR, STOCK_ID, null, side, quantity, null);
    }

    private void givenAffordableBuy() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(walletWith(1_000_000L)));
    }

    // ---------- 성공 ----------

    @Test
    @DisplayName("신규 접수 성공: requests·success 만 1 증가")
    void 성공_계측() {
        givenAffordableBuy();
        given(orderRepository.findById(ORDER_ID)).willReturn(Optional.empty());

        orderService.placeOrder(USER_ID, request("BUY", 10L));

        assertThat(counter("order.requests")).isEqualTo(1.0);
        assertThat(counter("order.success")).isEqualTo(1.0);
        assertThat(counter("order.duplicate")).isEqualTo(0.0);
        assertThat(counter("order.failure", "outcome", "rejected")).isEqualTo(0.0);
        assertThat(counter("order.failure", "outcome", "error")).isEqualTo(0.0);
    }

    // ---------- 중복 (멱등) ----------

    @Test
    @DisplayName("동일 내용 재요청(선조회 히트): requests·duplicate 만 1 증가")
    void 중복_선조회_계측() {
        Order existing = Order.accept(ORDER_ID, USER_ID, STOCK_ID, OrderSide.BUY, 10L, PRICE);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(orderRepository.findById(ORDER_ID)).willReturn(Optional.of(existing));

        orderService.placeOrder(USER_ID, request("BUY", 10L));

        assertThat(counter("order.requests")).isEqualTo(1.0);
        assertThat(counter("order.duplicate")).isEqualTo(1.0);
        assertThat(counter("order.success")).isEqualTo(0.0);
    }

    @Test
    @DisplayName("동시 저장 PK충돌 후 재조회 수렴도 duplicate 로 계측된다")
    void 중복_동시성수렴_계측() {
        Order concurrent = Order.accept(ORDER_ID, USER_ID, STOCK_ID, OrderSide.BUY, 10L, PRICE);
        givenAffordableBuy();
        given(orderRepository.findById(ORDER_ID))
                .willReturn(Optional.empty(), Optional.of(concurrent));
        willThrow(new DataIntegrityViolationException("duplicate order_id"))
                .given(orderWriter).insert(org.mockito.ArgumentMatchers.any(Order.class));

        orderService.placeOrder(USER_ID, request("BUY", 10L));

        assertThat(counter("order.requests")).isEqualTo(1.0);
        assertThat(counter("order.duplicate")).isEqualTo(1.0);
        assertThat(counter("order.success")).isEqualTo(0.0);
    }

    // ---------- 실패: rejected (4xx) ----------

    @Test
    @DisplayName("잔액 부족(4xx): failure{outcome=rejected} 만 1 증가")
    void 실패_잔액부족_rejected_계측() {
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(orderRepository.findById(ORDER_ID)).willReturn(Optional.empty());
        given(stockRepository.existsById(STOCK_ID)).willReturn(true);
        given(gameQuoteService.currentQuote(STOCK_ID)).willReturn(quote(PRICE));
        given(walletRepository.findById(USER_ID)).willReturn(Optional.of(walletWith(500_000L)));

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", 10L)))
                .isInstanceOf(RuntimeException.class);

        assertThat(counter("order.requests")).isEqualTo(1.0);
        assertThat(counter("order.failure", "outcome", "rejected")).isEqualTo(1.0);
        assertThat(counter("order.failure", "outcome", "error")).isEqualTo(0.0);
        assertThat(counter("order.success")).isEqualTo(0.0);
    }

    @Test
    @DisplayName("동일 orderId·다른 내용(ORDER_ID_CONFLICT, 4xx): rejected 로 계측된다")
    void 실패_충돌_rejected_계측() {
        Order existing = Order.accept(ORDER_ID, USER_ID, STOCK_ID, OrderSide.BUY, 30L, PRICE);
        given(userRepository.findById(USER_ID)).willReturn(Optional.of(activeUser()));
        given(orderRepository.findById(ORDER_ID)).willReturn(Optional.of(existing));

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", 10L)))
                .isInstanceOf(RuntimeException.class);

        assertThat(counter("order.failure", "outcome", "rejected")).isEqualTo(1.0);
        assertThat(counter("order.duplicate")).isEqualTo(0.0);
    }

    // ---------- 실패: error (5xx / 예상 외) ----------

    @Test
    @DisplayName("예상치 못한 런타임 예외(비 CustomException): failure{outcome=error} 로 계측된다")
    void 실패_예상외_error_계측() {
        givenAffordableBuy();
        given(orderRepository.findById(ORDER_ID)).willReturn(Optional.empty());
        willThrow(new IllegalStateException("boom"))
                .given(orderWriter).insert(org.mockito.ArgumentMatchers.any(Order.class));

        assertThatThrownBy(() -> orderService.placeOrder(USER_ID, request("BUY", 10L)))
                .isInstanceOf(IllegalStateException.class);

        assertThat(counter("order.requests")).isEqualTo(1.0);
        assertThat(counter("order.failure", "outcome", "error")).isEqualTo(1.0);
        assertThat(counter("order.failure", "outcome", "rejected")).isEqualTo(0.0);
    }
}
