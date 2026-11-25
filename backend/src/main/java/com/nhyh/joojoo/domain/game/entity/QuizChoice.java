package com.nhyh.joojoo.domain.game.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 퀴즈 문제의 선지. 한 문제에 1~3번 선지가 존재한다. */
@Entity
@Table(
        name = "quiz_choices",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_quiz_choices_quiz_choice_no",
                columnNames = {"game_quiz_id", "choice_no"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuizChoice extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "quiz_choice_id")
    private Long id;

    @Column(name = "game_quiz_id", nullable = false)
    private Long gameQuizId;

    @Column(name = "choice_no", nullable = false)
    private Integer choiceNo;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Builder
    private QuizChoice(Long gameQuizId, Integer choiceNo, String content) {
        this.gameQuizId = gameQuizId;
        this.choiceNo = choiceNo;
        this.content = content;
    }
}
