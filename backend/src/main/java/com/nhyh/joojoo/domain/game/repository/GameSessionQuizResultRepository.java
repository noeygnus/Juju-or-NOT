package com.nhyh.joojoo.domain.game.repository;

import com.nhyh.joojoo.domain.game.entity.GameSessionQuizResult;
import com.nhyh.joojoo.domain.game.entity.GameSessionQuizResultId;
import com.nhyh.joojoo.domain.game.entity.GameSessionStatus;
import com.nhyh.joojoo.domain.game.entity.GameType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GameSessionQuizResultRepository
        extends JpaRepository<GameSessionQuizResult, GameSessionQuizResultId> {

    /**
     * 세션에 배정된 특정 퀴즈의 출제/답안 기록을 조회한다.
     */
    Optional<GameSessionQuizResult> findByGameSessionIdAndGameQuizId(Long gameSessionId, Long gameQuizId);

    /**
     * 세션에 출제된 전체 문제의 출제/답안 기록을 출제 순서대로 조회한다. (종료 집계·결과 반환용)
     */
    List<GameSessionQuizResult> findByGameSessionIdOrderByQuestionOrderAsc(Long gameSessionId);

    /**
     * 주어진 문제들에 대해 전체 사용자 기준 글로벌 오답률 집계를 구한다.
     * 분모는 답안을 제출한 건(selected_choice_no is not null), 분자는 그 중 오답 건이다.
     */
    @Query("""
            select r.gameQuizId as gameQuizId,
                   count(r) as answeredCount,
                   sum(case when r.isCorrect = false then 1L else 0L end) as wrongCount
            from GameSessionQuizResult r
            join GameSession s on s.id = r.gameSessionId
            where s.gameType = :gameType
              and s.status = :status
              and r.selectedChoiceNo is not null
              and r.gameQuizId in :quizIds
            group by r.gameQuizId
            """)
    List<QuizWrongRateProjection> findGlobalWrongRates(
            @Param("gameType") GameType gameType,
            @Param("status") GameSessionStatus status,
            @Param("quizIds") List<Long> quizIds);
}
