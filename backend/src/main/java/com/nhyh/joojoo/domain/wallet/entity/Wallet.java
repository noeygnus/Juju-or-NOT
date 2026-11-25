package com.nhyh.joojoo.domain.wallet.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 사용자 지갑(현금 잔액). user_id 를 PK 로 갖는다. 현금은 게임 수익으로만 적립된다. */
@Entity
@Table(name = "wallets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Wallet extends BaseEntity {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "balance", nullable = false)
    private Long balance;

    // 예약(지정가) 매수로 선점된 금액(원). 총잔액(balance)은 그대로 두고 이 값만큼 잠근다.
    // 가용현금 = balance - reservedBalance. 접수 시 늘리고, 체결/취소/만료 시 줄인다.
    @Column(name = "reserved_balance", nullable = false)
    private Long reservedBalance;

    // 잔액 동시 갱신 충돌을 감지하기 위한 낙관적 락 버전.
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    private Wallet(Long userId, Long balance) {
        this.userId = userId;
        this.balance = balance;
        this.reservedBalance = 0L;
    }

    /** 온보딩 완료 사용자의 빈 지갑(잔액 0원)을 생성한다. */
    public static Wallet createEmpty(Long userId) {
        return new Wallet(userId, 0L);
    }

    /** 잔액이 amount(원) 이상인지. 매수 접수 전 사전 검증에 사용한다. */
    public boolean canAfford(long amount) {
        return balance >= amount;
    }

    /** 예약을 제외하고 실제로 주문에 쓸 수 있는 가용현금(원). */
    public long availableBalance() {
        return balance - reservedBalance;
    }

    /** 가용현금이 amount(원) 이상이라 예약 가능한지. 예약 접수 전 사전 검증에 사용한다. */
    public boolean canReserve(long amount) {
        return availableBalance() >= amount;
    }

    /**
     * 예약 매수 접수: amount(원)을 선점한다. 총잔액은 그대로 두고 가용현금만 줄인다.
     * 호출 전 canReserve 로 검증해야 한다.
     */
    public void reserve(long amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("예약 금액은 음수일 수 없습니다: " + amount);
        }
        if (availableBalance() < amount) {
            throw new IllegalStateException(
                    "가용현금이 부족합니다. available=" + availableBalance() + ", amount=" + amount);
        }
        this.reservedBalance += amount;
    }

    /**
     * 예약 해제: 선점했던 amount(원)을 되돌린다. 체결(선점분 정산)·취소·만료 시 호출한다.
     * 예약액보다 많이 해제할 수 없다.
     */
    public void release(long amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("해제 금액은 음수일 수 없습니다: " + amount);
        }
        if (reservedBalance < amount) {
            throw new IllegalStateException(
                    "예약액보다 많이 해제할 수 없습니다. reserved=" + reservedBalance + ", amount=" + amount);
        }
        this.reservedBalance -= amount;
    }

    /** 매수 체결: 잔액에서 amount(원)을 차감한다. 호출 전 canAfford 로 검증해야 한다. */
    public void debit(long amount) {
        if (balance < amount) {
            throw new IllegalStateException("잔액이 부족합니다. balance=" + balance + ", amount=" + amount);
        }
        this.balance -= amount;
    }

    /** 잔액에 amount(원)를 적립한다. 매도 체결·게임 보상 등에 사용. 음수 적립은 허용하지 않는다. */
    public void deposit(long amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("적립 금액은 음수일 수 없습니다: " + amount);
        }
        this.balance += amount;
    }
}
