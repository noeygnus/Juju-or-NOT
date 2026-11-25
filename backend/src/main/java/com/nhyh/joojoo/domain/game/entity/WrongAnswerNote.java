package com.nhyh.joojoo.domain.game.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 사용자별 오답노트 항목. (user_id, game_quiz_id) 당 1행으로 유지되어 같은 퀴즈가 중복되지 않는다.
 * 게임 종료 시 오답을 기록하며, 같은 퀴즈를 다시 틀리면 최신 오답으로 갱신하고 wrong_count 를 누적한다.
 */
@Entity
@Table(
        name = "wrong_answer_notes",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_wrong_answer_notes_user_quiz",
                columnNames = {"user_id", "game_quiz_id"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WrongAnswerNote extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "wrong_answer_note_id")
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "game_quiz_id", nullable = false)
    private Long gameQuizId;

    // 가장 최근에 이 퀴즈를 틀렸을 때 고른 선지 번호.
    @Column(name = "selected_choice_no", nullable = false)
    private Integer selectedChoiceNo;

    // 이 퀴즈를 틀린 누적 횟수. 최초 기록 시 1, 재오답 시마다 +1.
    @Column(name = "wrong_count", nullable = false)
    private Integer wrongCount;

    // 가장 최근에 이 퀴즈를 틀린 게임 세션. (추적용)
    @Column(name = "last_wrong_session_id", nullable = false)
    private Long lastWrongSessionId;

    // 가장 최근에 이 퀴즈를 틀린 시각.
    @Column(name = "last_wrong_at", nullable = false)
    private Instant lastWrongAt;

    private WrongAnswerNote(Long userId, Long gameQuizId, Integer selectedChoiceNo,
            Long lastWrongSessionId, Instant lastWrongAt) {
        this.userId = userId;
        this.gameQuizId = gameQuizId;
        this.selectedChoiceNo = selectedChoiceNo;
        this.wrongCount = 1;
        this.lastWrongSessionId = lastWrongSessionId;
        this.lastWrongAt = lastWrongAt;
    }

    /**
     * 이 퀴즈를 처음 틀렸을 때 오답노트 항목을 생성한다. (wrong_count = 1)
     */
    public static WrongAnswerNote firstWrong(Long userId, Long gameQuizId, Integer selectedChoiceNo,
            Long lastWrongSessionId, Instant lastWrongAt) {
        return new WrongAnswerNote(userId, gameQuizId, selectedChoiceNo, lastWrongSessionId, lastWrongAt);
    }

    /**
     * 이미 오답노트에 있는 퀴즈를 다시 틀렸을 때 최신 오답으로 갱신하고 오답 횟수를 누적한다.
     */
    public void recordWrongAgain(Long lastWrongSessionId, Integer selectedChoiceNo, Instant lastWrongAt) {
        this.selectedChoiceNo = selectedChoiceNo;
        this.lastWrongSessionId = lastWrongSessionId;
        this.lastWrongAt = lastWrongAt;
        this.wrongCount += 1;
    }
}
