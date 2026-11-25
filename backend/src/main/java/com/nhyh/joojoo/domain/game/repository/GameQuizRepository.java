package com.nhyh.joojoo.domain.game.repository;

import com.nhyh.joojoo.domain.game.entity.GameQuiz;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GameQuizRepository extends JpaRepository<GameQuiz, Long> {

    /**
     * 카테고리에 해당하는 퀴즈를 무작위로 limit개 조회한다.
     * category 는 enum 이름(VARCHAR 저장값)으로 전달한다.
     */
    @Query(value = "SELECT * FROM game_quiz WHERE category = :category ORDER BY RANDOM() LIMIT :limit",
            nativeQuery = true)
    List<GameQuiz> findRandomByCategory(@Param("category") String category, @Param("limit") int limit);
}
