package com.nhyh.joojoo.domain.chat.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 챗봇 대화 세션. 사이드바의 대화 1건에 대응하며, 첫 사용자 질문으로 title 이 설정된다. */
@Entity
@Table(name = "chat_conversations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatConversation extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "chat_conversation_id")
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    private ChatConversation(Long userId, String title) {
        this.userId = userId;
        this.title = title;
    }

    /** 새 대화를 생성한다. title 은 첫 사용자 질문으로 설정한다. */
    public static ChatConversation create(Long userId, String title) {
        return new ChatConversation(userId, title);
    }
}
