package com.nhyh.joojoo.domain.game.controller;

import com.nhyh.joojoo.domain.game.dto.AnswerSubmitRequest;
import com.nhyh.joojoo.domain.game.dto.AnswerSubmitResponse;
import com.nhyh.joojoo.domain.game.dto.GameFinishRequest;
import com.nhyh.joojoo.domain.game.dto.GameFinishResponse;
import com.nhyh.joojoo.domain.game.service.GameSessionService;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/running-quiz-game")
@RequiredArgsConstructor
public class RunningQuizGameController {

    private final GameSessionService gameSessionService;

    /**
     * 러닝 퀴즈 게임에서 선택한 답안을 제출한다. 서버가 정답 여부를 판정하고 결과를 저장한 뒤
     * 정답 여부와 정답 선지·해설을 반환한다.
     */
    @PostMapping("/{gameSessionId}/answers")
    public ResponseEntity<ApiResponse<AnswerSubmitResponse>> submitAnswer(
            @PathVariable Long gameSessionId,
            @RequestBody AnswerSubmitRequest request,
            @CurrentUserId Long userId) {

        AnswerSubmitResponse data = gameSessionService.submitAnswer(userId, gameSessionId, request);

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(ApiResponse.success(HttpStatus.OK.value(), "답안이 제출되었습니다.", data));
    }

    /**
     * 러닝 퀴즈 게임을 종료한다. 서버가 저장된 답안 기록으로 정답/오답을 집계하고 보상을 지급한 뒤
     * 최종 게임 결과를 반환한다. 중복 종료 요청은 기존 결과를 그대로 반환한다.
     */
    @PostMapping("/{gameSessionId}/finish")
    public ResponseEntity<ApiResponse<GameFinishResponse>> finishGame(
            @PathVariable Long gameSessionId,
            @RequestBody GameFinishRequest request,
            @CurrentUserId Long userId) {

        GameFinishResponse data = gameSessionService.finishGame(userId, gameSessionId, request);

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(ApiResponse.success(HttpStatus.OK.value(), "게임이 종료되었습니다.", data));
    }
}
