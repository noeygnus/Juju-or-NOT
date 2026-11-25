package com.nhyh.joojoo.domain.game.repository;

import com.nhyh.joojoo.domain.game.entity.WrongAnswerNote;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WrongAnswerNoteRepository extends JpaRepository<WrongAnswerNote, Long> {

    /**
     * 특정 사용자의 특정 퀴즈 오답노트 항목을 조회한다. (게임 종료 시 오답 upsert 판단용)
     */
    Optional<WrongAnswerNote> findByUserIdAndGameQuizId(Long userId, Long gameQuizId);

    /**
     * 특정 사용자의 오답노트 전체를 조회한다. (오답노트 목록 조회용. 퀴즈 단위로 유일하다.)
     */
    List<WrongAnswerNote> findByUserId(Long userId);
}
