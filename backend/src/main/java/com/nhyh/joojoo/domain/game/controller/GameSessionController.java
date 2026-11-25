package com.nhyh.joojoo.domain.game.controller;

import com.nhyh.joojoo.domain.game.dto.GameSessionStartResponse;
import com.nhyh.joojoo.domain.game.entity.QuizCategory;
import com.nhyh.joojoo.domain.game.service.GameSessionService;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/game-sessions")
@RequiredArgsConstructor
public class GameSessionController {

    private final GameSessionService gameSessionService;

    @PostMapping
    public ResponseEntity<ApiResponse<GameSessionStartResponse>> startGame(
            @RequestParam String category,
            @CurrentUserId Long userId) {

        QuizCategory quizCategory = QuizCategory.from(category);
        GameSessionStartResponse data = gameSessionService.startGame(userId, quizCategory);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(HttpStatus.CREATED.value(), "게임 세션이 생성되었습니다.", data));
    }
}
