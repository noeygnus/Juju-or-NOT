package com.nhyh.joojoo.domain.game.entity;

import com.nhyh.joojoo.global.entity.CreatedOnlyBaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 한 게임 세션에서 출제된 퀴즈와 그 답안 결과. (game_session_id, game_quiz_id) 복합 키.
 * 세션 시작 시 출제된 퀴즈와 출제 순서를 기록하고, 답안 제출 시 selected_choice_no/is_correct 를 채운다.
 */
@Entity
@Table(
        name = "game_session_quiz_results",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_game_session_quiz_results_session_order",
                columnNames = {"game_session_id", "question_order"}
        )
)
@IdClass(GameSessionQuizResultId.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GameSessionQuizResult extends CreatedOnlyBaseEntity {

    @Id
    @Column(name = "game_session_id")
    private Long gameSessionId;

    @Id
    @Column(name = "game_quiz_id")
    private Long gameQuizId;

    @Column(name = "question_order", nullable = false)
    private Integer questionOrder;

    // 답안 제출 전에는 null 이며, 제출 시점에 설정된다.
    @Column(name = "selected_choice_no")
    private Integer selectedChoiceNo;

    // 답안 제출 전에는 null 이며, 서버 채점 결과로 설정된다.
    @Column(name = "is_correct")
    private Boolean isCorrect;

    // 답안 제출 전에는 null 이며, 실제 답안 제출 시점에 설정된다.
    @Column(name = "answered_at")
    private Instant answeredAt;

    private GameSessionQuizResult(Long gameSessionId, Long gameQuizId, Integer questionOrder) {
        this.gameSessionId = gameSessionId;
        this.gameQuizId = gameQuizId;
        this.questionOrder = questionOrder;
    }

    /**
     * 세션 시작 시 출제된 퀴즈를 출제 순서와 함께 기록한다. 답안 관련 필드는 아직 비어 있다.
     */
    public static GameSessionQuizResult serve(Long gameSessionId, Long gameQuizId, Integer questionOrder) {
        return new GameSessionQuizResult(gameSessionId, gameQuizId, questionOrder);
    }

    /**
     * 답안 제출 시 선택한 선지 번호와 서버 채점 결과, 제출 시각을 기록한다.
     */
    public void submitAnswer(int selectedChoiceNo, boolean isCorrect, Instant answeredAt) {
        this.selectedChoiceNo = selectedChoiceNo;
        this.isCorrect = isCorrect;
        this.answeredAt = answeredAt;
    }
}
