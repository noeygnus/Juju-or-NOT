package com.nhyh.joojoo.domain.wallet.repository;

/** 유저별 코인 유입액 합계 집계 결과(Spring Data 프로젝션). */
public interface UserRewardSum {

    Long getUserId();

    Long getTotal();
}
