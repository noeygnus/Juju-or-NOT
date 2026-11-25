package com.nhyh.joojoo.domain.chat.entity;

/**
 * 챗봇 메시지의 발화 주체.
 * USER(사용자 질문) / ASSISTANT(챗봇 답변).
 */
public enum ChatMessageRole {
    USER,
    ASSISTANT
}
