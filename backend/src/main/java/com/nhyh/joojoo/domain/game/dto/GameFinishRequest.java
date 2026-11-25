package com.nhyh.joojoo.domain.game.dto;

/**
 * 게임 종료 요청. 러닝 게임에서 획득한 코인·돈주머니 개수와 새와 충돌한 횟수를 전달하며,
 * 문제별 답안·정답 여부는 서버에 저장된 기록을 기준으로 집계한다.
 */
public record GameFinishRequest(
        Integer collectedCoinCount,
        Integer collectedMoneyBagCount,
        Integer collisionCount
) {
}
