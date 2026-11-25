package com.nhyh.joojoo.domain.game.repository;

import com.nhyh.joojoo.domain.game.entity.GameResult;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GameResultRepository extends JpaRepository<GameResult, Long> {

    /**
     * 세션의 최종 집계 결과를 조회한다. (종료 요청 멱등 반환용)
     */
    Optional<GameResult> findByGameSessionId(Long gameSessionId);
}
