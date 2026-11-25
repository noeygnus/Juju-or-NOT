package com.nhyh.joojoo.domain.wallet.entity;

/** 지갑 자산 변동의 사유. 원장(money_transactions)에 기록된다. */
public enum MoneyTransactionType {
    /** 러닝 퀴즈 게임 종료 시 지급되는 보상 적립. */
    GAME_REWARD
}
