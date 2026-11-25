package com.nhyh.joojoo.domain.chat.controller;

import com.nhyh.joojoo.domain.chat.dto.ConversationBulkDeleteResponse;
import com.nhyh.joojoo.domain.chat.dto.ConversationDeleteResponse;
import com.nhyh.joojoo.domain.chat.dto.ConversationDetail;
import com.nhyh.joojoo.domain.chat.dto.ConversationSummary;
import com.nhyh.joojoo.domain.chat.service.ChatCommandService;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.response.ApiResponse;
import java.util.List;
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
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatCommandService chatCommandService;

    /**
     * 로그인 사용자의 챗봇 대화 목록을 최근순으로 조회한다.
     * limit 을 지정하지 않으면 전체를 반환한다.
     */
    @GetMapping("/conversations")
    public ResponseEntity<ApiResponse<List<ConversationSummary>>> getConversations(
            @RequestParam(required = false) Integer limit,
            @CurrentUserId Long userId) {
        List<ConversationSummary> data = chatCommandService.getConversations(userId, limit);
        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "대화 목록 조회 성공", data));
    }

    /**
     * 특정 대화의 전체 메시지 내역을 시간순(오래된 → 최신)으로 조회한다.
     * 본인 소유가 아닌 대화는 403, 존재하지 않는 대화는 404 로 응답한다.
     */
    @GetMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<ApiResponse<ConversationDetail>> getConversationDetail(
            @PathVariable Long conversationId,
            @CurrentUserId Long userId) {
        ConversationDetail data = chatCommandService.getConversationDetail(userId, conversationId);
        return ResponseEntity.ok(
                ApiResponse.success(HttpStatus.OK.value(), "대화 상세 조회 성공", data));
    }

    /**
     * 로그인 사용자 본인의 모든 대화를 삭제한다(사이드바 전체 삭제). 하위 메시지도 함께 삭제된다.
     * 삭제 대상은 항상 본인이므로 403 은 발생하지 않으며, 삭제할 대화가 없어도 200 + deletedCount 0 으로 응답한다.
     */
    @DeleteMapping("/conversations")
    public ResponseEntity<ApiResponse<ConversationBulkDeleteResponse>> deleteAllConversations(
            @CurrentUserId Long userId) {
        int deletedCount = chatCommandService.deleteAllConversations(userId);
        return ResponseEntity.ok(ApiResponse.success(
                HttpStatus.OK.value(), "대화 전체 삭제 성공",
                new ConversationBulkDeleteResponse(deletedCount)));
    }

    /**
     * 로그인 사용자 본인 소유의 대화를 삭제한다. 하위 메시지도 함께 삭제된다.
     * 본인 소유가 아닌 대화는 403, 존재하지 않는 대화는 404 로 응답한다.
     */
    @DeleteMapping("/conversations/{conversationId}")
    public ResponseEntity<ApiResponse<ConversationDeleteResponse>> deleteConversation(
            @PathVariable Long conversationId,
            @CurrentUserId Long userId) {
        Long deletedId = chatCommandService.deleteConversation(userId, conversationId);
        return ResponseEntity.ok(ApiResponse.success(
                HttpStatus.OK.value(), "대화 삭제 성공",
                new ConversationDeleteResponse(deletedId)));
    }
}
