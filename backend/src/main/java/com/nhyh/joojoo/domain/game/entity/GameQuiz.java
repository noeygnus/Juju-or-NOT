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
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 러닝 퀴즈 게임의 퀴즈 문제. 선지는 QuizChoice 로 분리 저장한다. */
@Entity
@Table(name = "game_quiz")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GameQuiz extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "game_quiz_id")
    private Long id;

    @Column(name = "question", nullable = false, columnDefinition = "TEXT")
    private String question;

    @Column(name = "correct_choice_no", nullable = false)
    private Integer correctChoiceNo;

    @Column(name = "explanation", columnDefinition = "TEXT")
    private String explanation;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private QuizCategory category;

    @Builder
    private GameQuiz(String question, Integer correctChoiceNo, String explanation, QuizCategory category) {
        this.question = question;
        this.correctChoiceNo = correctChoiceNo;
        this.explanation = explanation;
        this.category = category;
    }
}
