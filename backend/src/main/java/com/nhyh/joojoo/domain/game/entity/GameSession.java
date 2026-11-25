package com.nhyh.joojoo.domain.game.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 러닝 퀴즈 게임 세션. 사용자가 게임을 시작할 때마다 1행 생성된다. */
@Entity
@Table(name = "game_sessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GameSession extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "game_session_id")
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private GameSessionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "game_type", nullable = false, length = 40)
    private GameType gameType;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    // 게임 종료 전에는 null 이며, 종료 시점에 설정된다.
    @Column(name = "finished_at")
    private Instant finishedAt;

    private GameSession(Long userId, GameType gameType, Instant startedAt) {
        this.userId = userId;
        this.gameType = gameType;
        this.startedAt = startedAt;
        this.status = GameSessionStatus.PLAYING;
    }

    /**
     * 새 게임 세션을 PLAYING 상태로 시작한다.
     */
    public static GameSession start(Long userId, GameType gameType, Instant startedAt) {
        return new GameSession(userId, gameType, startedAt);
    }

    /**
     * 게임 세션을 종료 상태(FINISHED)로 전이하고 종료 시각을 기록한다.
     */
    public void finish(Instant finishedAt) {
        this.status = GameSessionStatus.FINISHED;
        this.finishedAt = finishedAt;
    }
}
