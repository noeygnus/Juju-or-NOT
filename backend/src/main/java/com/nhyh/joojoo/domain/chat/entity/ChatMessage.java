package com.nhyh.joojoo.domain.chat.entity;

import com.nhyh.joojoo.global.entity.CreatedOnlyBaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 대화 안의 개별 발화 1건. 한 번 기록되면 수정되지 않는 append-only 데이터다.
 * request_id(USER 메시지에만 기록)로 대화하기 요청의 멱등성을 보장한다.
 */
@Entity
@Table(name = "chat_messages")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage extends CreatedOnlyBaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "chat_message_id")
    private Long id;

    @Column(name = "chat_conversation_id", nullable = false)
    private Long chatConversationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 20)
    private ChatMessageRole role;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    // 답변 근거 출처. ASSISTANT 메시지에만 값이 있고 USER 는 null.
    @Column(name = "source", length = 500)
    private String source;

    // 대화하기 요청의 멱등성 키. USER 메시지에만 기록하며 ASSISTANT 는 null.
    @Column(name = "request_id", columnDefinition = "uuid")
    private UUID requestId;

    private ChatMessage(Long chatConversationId, ChatMessageRole role, String content,
                        String source, UUID requestId) {
        this.chatConversationId = chatConversationId;
        this.role = role;
        this.content = content;
        this.source = source;
        this.requestId = requestId;
    }

    /** 사용자 질문 메시지를 생성한다. */
    public static ChatMessage userMessage(Long chatConversationId, String content, UUID requestId) {
        return new ChatMessage(chatConversationId, ChatMessageRole.USER, content, null, requestId);
    }

    /** 챗봇 답변 메시지를 생성한다. */
    public static ChatMessage assistantMessage(Long chatConversationId, String content, String source) {
        return new ChatMessage(chatConversationId, ChatMessageRole.ASSISTANT, content, source, null);
    }
}
