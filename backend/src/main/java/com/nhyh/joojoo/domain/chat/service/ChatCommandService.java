package com.nhyh.joojoo.domain.chat.service;

import com.nhyh.joojoo.domain.chat.dto.ConversationDetail;
import com.nhyh.joojoo.domain.chat.dto.ConversationMessage;
import com.nhyh.joojoo.domain.chat.dto.ConversationSummary;
import com.nhyh.joojoo.domain.chat.entity.ChatConversation;
import com.nhyh.joojoo.domain.chat.repository.ChatConversationRepository;
import com.nhyh.joojoo.domain.chat.repository.ChatMessageRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 대화하기 조회·관리 로직. 쓰기 흐름(STOMP)을 담당하는 {@link ChatService} 와 분리해
 * HTTP 요청 기반 대화 조회/삭제를 담당한다. 조회는 읽기 전용이 기본이며, 쓰기 메서드는 개별로 재정의한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChatCommandService {

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;

    /**
     * 로그인 사용자의 대화 목록을 최근순(updatedAt 내림차순)으로 조회한다.
     * limit 이 없거나 0 이하면 전체를 반환한다(명세상 별도 검증/에러 없음).
     */
    public List<ConversationSummary> getConversations(Long userId, Integer limit) {
        Pageable pageable = (limit != null && limit > 0)
                ? PageRequest.of(0, limit)
                : Pageable.unpaged();
        return conversationRepository.findByUserIdOrderByUpdatedAtDesc(userId, pageable).stream()
                .map(ConversationSummary::from)
                .toList();
    }

    /**
     * 특정 대화의 전체 메시지를 시간순(오래된 → 최신)으로 조회한다.
     * 대화가 없으면 CONVERSATION_NOT_FOUND, 본인 소유가 아니면 CONVERSATION_ACCESS_DENIED 를 던진다.
     */
    public ConversationDetail getConversationDetail(Long userId, Long conversationId) {
        ChatConversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new CustomException(ErrorCode.CONVERSATION_NOT_FOUND));
        if (!conversation.getUserId().equals(userId)) {
            throw new CustomException(ErrorCode.CONVERSATION_ACCESS_DENIED);
        }
        List<ConversationMessage> messages =
                chatMessageRepository.findByChatConversationIdOrderByCreatedAtAscIdAsc(conversationId).stream()
                        .map(ConversationMessage::from)
                        .toList();
        return ConversationDetail.of(conversation, messages);
    }

    /**
     * 로그인 사용자 본인 소유의 대화를 삭제한다. 하위 메시지는 DB FK 의 ON DELETE CASCADE 로 함께 삭제된다.
     * 대화가 없으면 CONVERSATION_NOT_FOUND, 본인 소유가 아니면 CONVERSATION_ACCESS_DENIED 를 던진다.
     */
    @Transactional
    public Long deleteConversation(Long userId, Long conversationId) {
        ChatConversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new CustomException(ErrorCode.CONVERSATION_NOT_FOUND));
        if (!conversation.getUserId().equals(userId)) {
            throw new CustomException(ErrorCode.CONVERSATION_ACCESS_DENIED);
        }
        conversationRepository.delete(conversation);
        return conversationId;
    }

    /**
     * 로그인 사용자 본인의 모든 대화를 삭제한다(사이드바 전체 삭제). 하위 메시지는 DB FK 의 ON DELETE CASCADE 로 함께 삭제된다.
     * 삭제 대상은 항상 본인이므로 소유권 검증이 필요 없고, 삭제할 대화가 없으면 0 을 반환하며 성공으로 처리한다.
     *
     * @return 실제로 삭제된 대화 수
     */
    @Transactional
    public int deleteAllConversations(Long userId) {
        return conversationRepository.deleteByUserId(userId);
    }
}
