package com.nhyh.joojoo.domain.wallet.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WalletTest {

    private Wallet walletWith(long balance) {
        Wallet wallet = Wallet.createEmpty(1L);
        wallet.deposit(balance);
        return wallet;
    }

    @Test
    @DisplayName("credit 은 잔액을 적립하고 debit 은 잔액을 차감한다")
    void 입출금() {
        Wallet wallet = walletWith(1_000L);

        wallet.debit(300L);

        assertThat(wallet.getBalance()).isEqualTo(700L);
    }

    @Test
    @DisplayName("잔액보다 큰 금액을 debit 하면 예외가 발생한다")
    void 잔액_부족_차감() {
        Wallet wallet = walletWith(100L);

        assertThatThrownBy(() -> wallet.debit(101L))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("canAfford 는 잔액 이상 여부를 반환한다")
    void 잔액_확인() {
        Wallet wallet = walletWith(500L);

        assertThat(wallet.canAfford(500L)).isTrue();
        assertThat(wallet.canAfford(501L)).isFalse();
    }

    @Test
    @DisplayName("reserve 는 총잔액은 그대로 두고 가용현금만 줄인다")
    void 예약_선점() {
        Wallet wallet = walletWith(1_000L);

        wallet.reserve(300L);

        assertThat(wallet.getBalance()).isEqualTo(1_000L);       // 총잔액 유지
        assertThat(wallet.getReservedBalance()).isEqualTo(300L);
        assertThat(wallet.availableBalance()).isEqualTo(700L);   // 가용현금만 감소
    }

    @Test
    @DisplayName("canReserve 는 가용현금 기준으로 판정한다")
    void 예약_가능_확인() {
        Wallet wallet = walletWith(1_000L);
        wallet.reserve(300L);

        assertThat(wallet.canReserve(700L)).isTrue();
        assertThat(wallet.canReserve(701L)).isFalse();   // 총잔액(1000)엔 여유 있어도 가용(700) 초과면 불가
    }

    @Test
    @DisplayName("가용현금보다 많이 예약하면 예외가 발생한다")
    void 예약_초과() {
        Wallet wallet = walletWith(1_000L);
        wallet.reserve(800L);

        assertThatThrownBy(() -> wallet.reserve(201L))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("release 는 선점을 되돌려 가용현금을 복구한다")
    void 예약_해제() {
        Wallet wallet = walletWith(1_000L);
        wallet.reserve(300L);

        wallet.release(300L);

        assertThat(wallet.getReservedBalance()).isEqualTo(0L);
        assertThat(wallet.availableBalance()).isEqualTo(1_000L);
    }

    @Test
    @DisplayName("예약액보다 많이 해제하면 예외가 발생한다")
    void 해제_초과() {
        Wallet wallet = walletWith(1_000L);
        wallet.reserve(300L);

        assertThatThrownBy(() -> wallet.release(301L))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("예약 매수 체결 시 실제 체결액만 차감하고 선점을 해제하면 차액이 가용으로 환원된다")
    void 체결_차액_환원() {
        // 지정가 1,000원 × 30주 예약 매수 → 30,000원 선점
        Wallet wallet = walletWith(100_000L);
        wallet.reserve(30_000L);
        assertThat(wallet.availableBalance()).isEqualTo(70_000L);

        // 현재가 950원에 체결: 실제 체결액 28,500원 차감 + 선점 30,000원 해제
        wallet.debit(28_500L);
        wallet.release(30_000L);

        assertThat(wallet.getBalance()).isEqualTo(71_500L);      // 100,000 - 28,500
        assertThat(wallet.getReservedBalance()).isEqualTo(0L);
        assertThat(wallet.availableBalance()).isEqualTo(71_500L); // 차액 1,500원이 가용으로 환원
    }
}
