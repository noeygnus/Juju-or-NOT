package com.nhyh.joojoo.domain.wallet.entity;

import com.nhyh.joojoo.global.entity.CreatedOnlyBaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 지갑 자산 변동 원장. 잔액이 바뀔 때마다 한 번 기록되며 수정되지 않는 append-only 데이터다.
 * request_id(UNIQUE)로 동일 변동의 중복 기록을 차단하여 멱등성을 보장한다.
 */
@Entity
@Table(name = "money_transactions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MoneyTransaction extends CreatedOnlyBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "transaction_id")
    private Long id;

    // 변동을 유발한 요청의 멱등성 키. 동일 변동 재요청 시 UNIQUE 위반으로 중복 기록을 막는다.
    @Column(name = "request_id", columnDefinition = "uuid", nullable = false)
    private UUID requestId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    // 체결(trade)로 인한 변동이면 해당 trade 를 참조한다. 게임 보상 등은 null.
    @Column(name = "trade_id")
    private Long tradeId;

    // 잔액 변동액(적립 +, 차감 -).
    @Column(name = "change_amount", nullable = false)
    private Long changeAmount;

    // 변동이 반영된 직후의 지갑 잔액 스냅샷.
    @Column(name = "wallet_after", nullable = false)
    private Long walletAfter;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 40)
    private MoneyTransactionType transactionType;

    // 이 변동이 다른 변동을 되돌리는(취소) 것이면 원거래를 참조한다. 일반 변동은 null.
    @Column(name = "reversed_transaction_id")
    private Long reversedTransactionId;

    // 변동이 발생한 비즈니스 시각. 감사 시각(created_at)과 구분한다.
    @Column(name = "transacted_at", nullable = false)
    private Instant transactedAt;

    private MoneyTransaction(UUID requestId, Long userId, Long tradeId, Long changeAmount,
                            Long walletAfter, MoneyTransactionType transactionType,
                            Long reversedTransactionId, Instant transactedAt) {
        this.requestId = requestId;
        this.userId = userId;
        this.tradeId = tradeId;
        this.changeAmount = changeAmount;
        this.walletAfter = walletAfter;
        this.transactionType = transactionType;
        this.reversedTransactionId = reversedTransactionId;
        this.transactedAt = transactedAt;
    }

    /** 게임 보상 적립 변동을 생성한다. */
    public static MoneyTransaction gameReward(UUID requestId, Long userId, long changeAmount,
                                              long walletAfter, Instant transactedAt) {
        return new MoneyTransaction(requestId, userId, null, changeAmount, walletAfter,
                MoneyTransactionType.GAME_REWARD, null, transactedAt);
    }
}
