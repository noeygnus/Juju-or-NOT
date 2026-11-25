package com.nhyh.joojoo.domain.game.repository;

import com.nhyh.joojoo.domain.game.entity.GameSession;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GameSessionRepository extends JpaRepository<GameSession, Long> {
}
