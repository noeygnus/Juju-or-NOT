package com.nhyh.joojoo.domain.game.entity;

import com.nhyh.joojoo.global.entity.CreatedOnlyBaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 게임 세션의 최종 집계 결과. 세션당 1행만 생성된다. */
@Entity
@Table(name = "game_results")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GameResult extends CreatedOnlyBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "game_result_id")
    private Long id;

    @Column(name = "game_session_id", nullable = false)
    private Long gameSessionId;

    @Column(name = "correct_count", nullable = false)
    private Integer correctCount;

    @Column(name = "wrong_count", nullable = false)
    private Integer wrongCount;

    @Column(name = "collected_coin_count", nullable = false)
    private Integer collectedCoinCount;

    @Column(name = "collected_money_bag_count", nullable = false)
    private Integer collectedMoneyBagCount;

    @Column(name = "collision_count", nullable = false)
    private Integer collisionCount;

    @Column(name = "total_reward", nullable = false)
    private Long totalReward;

    @Builder
    private GameResult(Long gameSessionId, Integer correctCount, Integer wrongCount,
                       Integer collectedCoinCount, Integer collectedMoneyBagCount,
                       Integer collisionCount, Long totalReward) {
        this.gameSessionId = gameSessionId;
        this.correctCount = correctCount;
        this.wrongCount = wrongCount;
        this.collectedCoinCount = collectedCoinCount;
        this.collectedMoneyBagCount = collectedMoneyBagCount;
        this.collisionCount = collisionCount;
        this.totalReward = totalReward;
    }
}
