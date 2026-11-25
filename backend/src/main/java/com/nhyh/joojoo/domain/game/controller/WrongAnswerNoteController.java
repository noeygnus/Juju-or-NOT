package com.nhyh.joojoo.domain.game.controller;

import com.nhyh.joojoo.domain.game.dto.WrongAnswerNoteResponse;
import com.nhyh.joojoo.domain.game.dto.WrongAnswerNoteSort;
import com.nhyh.joojoo.domain.game.service.WrongAnswerNoteService;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class WrongAnswerNoteController {

    private static final int MAX_SIZE = 100;

    private final WrongAnswerNoteService wrongAnswerNoteService;

    /**
     * 로그인 사용자의 경제 러닝 퀴즈 오답노트를 조회한다. 잘못된 sort 값은 기본값(LATEST)으로 폴백한다.
     */
    @GetMapping("/me/wrong-answer-notes")
    public ResponseEntity<ApiResponse<WrongAnswerNoteResponse>> getWrongAnswerNotes(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "4") int size,
            @RequestParam(defaultValue = "LATEST") String sort,
            @CurrentUserId Long userId) {

        validatePaging(page, size);
        WrongAnswerNoteSort sortBy = WrongAnswerNoteSort.from(sort);

        WrongAnswerNoteResponse data = wrongAnswerNoteService.getWrongAnswerNotes(userId, page, size, sortBy);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "오답노트를 조회했습니다.", data));
    }

    /**
     * 로그인 사용자의 오답노트 항목 하나를 삭제한다. 이미 없는 항목은 멱등하게 성공 처리한다.
     */
    @DeleteMapping("/me/wrong-answer-notes/{wrongAnswerNoteId}")
    public ResponseEntity<ApiResponse<Void>> deleteWrongAnswerNote(
            @PathVariable Long wrongAnswerNoteId,
            @CurrentUserId Long userId) {

        wrongAnswerNoteService.deleteWrongAnswerNote(userId, wrongAnswerNoteId);

        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "오답노트를 삭제했습니다."));
    }

    private void validatePaging(int page, int size) {
        if (page < 0) {
            throw new CustomException(ErrorCode.INVALID_PAGE);
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new CustomException(ErrorCode.INVALID_SIZE);
        }
    }
}
