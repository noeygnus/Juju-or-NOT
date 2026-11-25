package com.nhyh.joojoo.domain.game.repository;

import com.nhyh.joojoo.domain.game.entity.QuizChoice;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizChoiceRepository extends JpaRepository<QuizChoice, Long> {

    /**
     * 여러 퀴즈의 선지를 한 번에 조회한다. (퀴즈별 선지 N+1 방지)
     */
    List<QuizChoice> findByGameQuizIdInOrderByChoiceNoAsc(List<Long> gameQuizIds);

    /**
     * 특정 퀴즈의 선지를 선지 번호 오름차순으로 조회한다.
     */
    List<QuizChoice> findByGameQuizIdOrderByChoiceNoAsc(Long gameQuizId);
}
