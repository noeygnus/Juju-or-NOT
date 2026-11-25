package com.nhyh.joojoo.stock.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HoldingTest {

    private Holding holdingWith(long quantity) {
        return Holding.open(1L, 10L, quantity, 1_000L);
    }

    @Test
    @DisplayName("open 은 예약 수량 0 으로 시작하고 가용수량은 보유수량과 같다")
    void 개시_예약0() {
        Holding holding = holdingWith(50L);

        assertThat(holding.getReservedQuantity()).isEqualTo(0L);
        assertThat(holding.availableQuantity()).isEqualTo(50L);
    }

    @Test
    @DisplayName("reserve 는 보유수량은 그대로 두고 가용수량만 줄인다")
    void 예약_선점() {
        Holding holding = holdingWith(50L);

        holding.reserve(30L);

        assertThat(holding.getQuantity()).isEqualTo(50L);          // 보유수량 유지
        assertThat(holding.getReservedQuantity()).isEqualTo(30L);
        assertThat(holding.availableQuantity()).isEqualTo(20L);    // 가용수량만 감소
    }

    @Test
    @DisplayName("canReserve 는 가용수량 기준으로 판정한다")
    void 예약_가능_확인() {
        Holding holding = holdingWith(50L);
        holding.reserve(30L);

        assertThat(holding.canReserve(20L)).isTrue();
        assertThat(holding.canReserve(21L)).isFalse();   // 보유(50)엔 여유 있어도 가용(20) 초과면 불가
    }

    @Test
    @DisplayName("가용수량보다 많이 예약하면 예외가 발생한다")
    void 예약_초과() {
        Holding holding = holdingWith(50L);
        holding.reserve(40L);

        assertThatThrownBy(() -> holding.reserve(11L))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("release 는 선점을 되돌려 가용수량을 복구한다")
    void 예약_해제() {
        Holding holding = holdingWith(50L);
        holding.reserve(30L);

        holding.release(30L);

        assertThat(holding.getReservedQuantity()).isEqualTo(0L);
        assertThat(holding.availableQuantity()).isEqualTo(50L);
    }

    @Test
    @DisplayName("예약 수량보다 많이 해제하면 예외가 발생한다")
    void 해제_초과() {
        Holding holding = holdingWith(50L);
        holding.reserve(30L);

        assertThatThrownBy(() -> holding.release(31L))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("예약 매도 체결 시 보유수량을 줄이고 선점을 해제하면 상태가 정합한다")
    void 체결_수량_정산() {
        // 30주 예약 매도 → 30주 선점 (가용 20주)
        Holding holding = holdingWith(50L);
        holding.reserve(30L);
        assertThat(holding.availableQuantity()).isEqualTo(20L);

        // 체결: 보유 30주 감소 + 선점 30주 해제
        holding.decrease(30L);
        holding.release(30L);

        assertThat(holding.getQuantity()).isEqualTo(20L);
        assertThat(holding.getReservedQuantity()).isEqualTo(0L);
        assertThat(holding.availableQuantity()).isEqualTo(20L);
    }
}
