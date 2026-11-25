package com.nhyh.joojoo.domain.portfolio.dto;

/**
 * 자산 거래 내역의 유형.
 * BUY/SELL 은 주식 체결(trades), GAME_REWARD 는 게임 보상(money_transactions)에서 온다.
 */
public enum TransactionType {
    BUY,
    SELL,
    GAME_REWARD
}
