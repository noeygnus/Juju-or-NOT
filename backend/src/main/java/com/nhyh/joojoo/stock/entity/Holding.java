package com.nhyh.joojoo.stock.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 사용자의 종목 보유 현황. (user_id, stock_id) 복합 키. */
@Entity
@Table(name = "holdings")
@IdClass(HoldingId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Holding extends BaseEntity {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Id
    @Column(name = "stock_id")
    private Long stockId;

    @Column(name = "quantity", nullable = false)
    private Long quantity;

    // 예약(지정가) 매도로 선점된 수량. 보유수량(quantity)은 그대로 두고 이 값만큼 잠근다.
    // 가용수량 = quantity - reservedQuantity. 접수 시 늘리고, 체결/취소/만료 시 줄인다.
    @Column(name = "reserved_quantity", nullable = false)
    private Long reservedQuantity;

    @Column(name = "average_price", nullable = false)
    private Long averagePrice;

    @Builder
    private Holding(Long userId, Long stockId, Long quantity, Long averagePrice) {
        this.userId = userId;
        this.stockId = stockId;
        this.quantity = quantity;
        this.averagePrice = averagePrice;
        this.reservedQuantity = 0L;
    }

    /** 최초 매수 체결 시 보유를 개시한다. 평단가는 체결가로 시작한다. */
    public static Holding open(Long userId, Long stockId, long quantity, long price) {
        return Holding.builder()
                .userId(userId).stockId(stockId)
                .quantity(quantity).averagePrice(price)
                .build();
    }

    /** 보유 수량이 qty 이상인지. (매도 체결 전 검증) */
    public boolean hasAtLeast(long qty) {
        return this.quantity >= qty;
    }

    /** 예약을 제외하고 실제로 매도에 쓸 수 있는 가용수량. */
    public long availableQuantity() {
        return this.quantity - this.reservedQuantity;
    }

    /** 가용수량이 qty 이상이라 예약 매도가 가능한지. 예약 접수 전 사전 검증에 사용한다. */
    public boolean canReserve(long qty) {
        return availableQuantity() >= qty;
    }

    /**
     * 예약 매도 접수: qty 만큼 선점한다. 보유수량은 그대로 두고 가용수량만 줄인다.
     * 호출 전 canReserve 로 검증해야 한다.
     */
    public void reserve(long qty) {
        if (qty < 0) {
            throw new IllegalArgumentException("예약 수량은 음수일 수 없습니다: " + qty);
        }
        if (availableQuantity() < qty) {
            throw new IllegalStateException(
                    "가용수량이 부족합니다. available=" + availableQuantity() + ", qty=" + qty);
        }
        this.reservedQuantity += qty;
    }

    /**
     * 예약 해제: 선점했던 qty 를 되돌린다. 체결(선점분 정산)·취소·만료 시 호출한다.
     * 예약 수량보다 많이 해제할 수 없다.
     */
    public void release(long qty) {
        if (qty < 0) {
            throw new IllegalArgumentException("해제 수량은 음수일 수 없습니다: " + qty);
        }
        if (this.reservedQuantity < qty) {
            throw new IllegalStateException(
                    "예약 수량보다 많이 해제할 수 없습니다. reserved=" + this.reservedQuantity + ", qty=" + qty);
        }
        this.reservedQuantity -= qty;
    }

    /** 매수 체결: 수량을 늘리고 가중평균 단가를 재계산한다. */
    public void increase(long addQty, long buyPrice) {
        long newQuantity = this.quantity + addQty;
        long totalCost = this.quantity * this.averagePrice + addQty * buyPrice;
        this.averagePrice = totalCost / newQuantity;   // 정수 나눗셈(원 단위 버림)
        this.quantity = newQuantity;
    }

    /** 매도 체결: 수량을 줄인다. 평단가는 유지한다. 호출 전 hasAtLeast 로 검증해야 한다. */
    public void decrease(long qty) {
        if (this.quantity < qty) {
            throw new IllegalStateException("보유 수량이 부족합니다. quantity=" + this.quantity + ", qty=" + qty);
        }
        this.quantity -= qty;
    }
}