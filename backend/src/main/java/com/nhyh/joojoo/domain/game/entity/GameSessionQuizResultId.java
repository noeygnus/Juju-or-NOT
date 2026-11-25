package com.nhyh.joojoo.domain.game.entity;

import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** GameSessionQuizResult 복합 키 (game_session_id + game_quiz_id). */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class GameSessionQuizResultId implements Serializable {

    private Long gameSessionId;

    private Long gameQuizId;
}
