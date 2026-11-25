package com.nhyh.joojoo.domain.chat.repository;

import com.nhyh.joojoo.domain.chat.entity.ChatMessage;
import com.nhyh.joojoo.domain.chat.entity.ChatMessageRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** 멱등성 조회: 동일 requestId 로 이미 저장된 USER 메시지를 찾는다. */
    Optional<ChatMessage> findByRequestId(UUID requestId);

    /**
     * 대화 상세 조회: 특정 대화의 전체 메시지를 시간순(오래된 → 최신)으로 조회한다.
     * createdAt 동일 시각 충돌 시 순서를 보장하기 위해 id 를 보조 정렬키로 둔다.
     */
    List<ChatMessage> findByChatConversationIdOrderByCreatedAtAscIdAsc(Long chatConversationId);

    /** 특정 USER 메시지 이후 같은 대화에서 처음 나오는 지정 role(ASSISTANT) 메시지를 찾는다(답변 매칭). */
    Optional<ChatMessage> findFirstByChatConversationIdAndRoleAndIdGreaterThanOrderByIdAsc(
            Long chatConversationId, ChatMessageRole role, Long id);
}
