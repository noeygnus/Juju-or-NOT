package com.nhyh.joojoo.domain.chat.service;

import com.nhyh.joojoo.domain.chat.client.ChatAiClient;
import com.nhyh.joojoo.domain.chat.client.ChatAiRequest;
import com.nhyh.joojoo.domain.chat.client.ChatAiResponse;
import com.nhyh.joojoo.domain.chat.dto.ChatAcceptResult;
import com.nhyh.joojoo.domain.chat.dto.ChatAnswer;
import com.nhyh.joojoo.domain.chat.dto.ChatSendCommand;
import com.nhyh.joojoo.domain.chat.entity.ChatConversation;
import com.nhyh.joojoo.domain.chat.entity.ChatMessage;
import com.nhyh.joojoo.domain.chat.entity.ChatMessageRole;
import com.nhyh.joojoo.domain.chat.repository.ChatConversationRepository;
import com.nhyh.joojoo.domain.chat.repository.ChatMessageRepository;
import com.nhyh.joojoo.domain.chat.service.ChatMarketContextProvider.MarketContext;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 대화하기 비즈니스 로직.
 * accept(질문 접수·저장·멱등성) 와 generateAnswer(AI 호출·답변 저장) 를 분리해,
 * 접수 직후 START, 답변 완료 시 DONE 을 비동기로 전달하는 STOMP 흐름을 지원한다.
 */
@Service
@RequiredArgsConstructor
public class ChatService {

    private static final int TITLE_MAX_LENGTH = 255;

    private final ChatConversationRepository conversationRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatAiClient chatAiClient;
    private final ChatMarketContextProvider marketContextProvider;

    /**
     * 질문을 접수한다. 멱등 재요청이면 기존 결과를 반환하고, 신규면 대화(필요 시 생성)와 USER 메시지를 저장한다.
     * request_id UNIQUE 제약이 동시성 이중 삽입을 막으며, 그 경우 DataIntegrityViolationException 이 전파된다.
     */
    @Transactional
    public ChatAcceptResult accept(Long userId, ChatSendCommand command) {
        String query = normalizeQuery(command.query());

        Optional<ChatAcceptResult> duplicate = resolveExisting(command.requestId());
        if (duplicate.isPresent()) {
            return duplicate.get();
        }

        ChatConversation conversation = resolveConversation(userId, command.conversationId(), query);
        boolean newConversation = command.conversationId() == null;
        ChatMessage userMessage = messageRepository.save(
                ChatMessage.userMessage(conversation.getId(), query, command.requestId()));
        return ChatAcceptResult.accepted(conversation.getId(), userMessage.getId(), newConversation);
    }

    /** 동일 requestId 로 이미 저장된 USER 메시지가 있으면 멱등 결과로 변환한다(없으면 empty). */
    @Transactional(readOnly = true)
    public Optional<ChatAcceptResult> resolveExisting(UUID requestId) {
        if (requestId == null) {
            return Optional.empty();
        }
        return messageRepository.findByRequestId(requestId).map(this::toDuplicateResult);
    }

    private ChatAcceptResult toDuplicateResult(ChatMessage userMessage) {
        Long conversationId = userMessage.getChatConversationId();
        return messageRepository.findFirstByChatConversationIdAndRoleAndIdGreaterThanOrderByIdAsc(
                        conversationId, ChatMessageRole.ASSISTANT, userMessage.getId())
                .map(answer -> ChatAcceptResult.duplicateDone(conversationId, userMessage.getId(),
                        new ChatAnswer(answer.getId(), answer.getContent(), answer.getSource(), answer.getCreatedAt())))
                .orElseGet(() -> ChatAcceptResult.duplicateInProgress(conversationId, userMessage.getId()));
    }

    private ChatConversation resolveConversation(Long userId, Long conversationId, String query) {
        if (conversationId == null) {
            return conversationRepository.save(ChatConversation.create(userId, toTitle(query)));
        }
        ChatConversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new CustomException(ErrorCode.CONVERSATION_NOT_FOUND));
        if (!conversation.getUserId().equals(userId)) {
            throw new CustomException(ErrorCode.CONVERSATION_ACCESS_DENIED);
        }
        return conversation;
    }

    /**
     * AI 서버를 호출해 답변을 생성·저장하고 대화 시각을 갱신한다.
     * AI 호출은 장시간 걸릴 수 있어 DB 트랜잭션 밖에서 수행한다(커넥션 점유 방지).
     */
    public ChatAnswer generateAnswer(Long conversationId, String query) {
        MarketContext context = marketContextProvider.resolve();
        ChatAiResponse response = chatAiClient.chat(
                new ChatAiRequest(toAiQuery(query, context), context.gameDate(), context.marketStatus()));

        ChatMessage assistant = messageRepository.save(ChatMessage.assistantMessage(
                conversationId, response.answer(), normalizeSource(response.sources())));
        conversationRepository.touchUpdatedAt(conversationId, assistant.getCreatedAt());

        return new ChatAnswer(assistant.getId(), assistant.getContent(), assistant.getSource(),
                assistant.getCreatedAt());
    }

    /**
     * AI 서버로 보낼 질문. 장중에는 AI 뉴스 핸들러가 "오늘" 이 들어간 질문을 검색도 하지 않고
     * 정보 없음으로 처리하므로 "지금" 으로 바꿔 전달한다. 장중 뉴스 검색 범위는 어차피 전일까지라
     * 당일 뉴스가 노출되지는 않으며, DB 에 저장되는 질문과 대화 title 은 원문을 그대로 쓴다.
     * 훗날 보유 종목·손익 데이터를 AI 로 전달하게 되면 "오늘 얼마 벌었어" 류 질문의 라우팅을 다시 확인해야 한다.
     */
    private String toAiQuery(String query, MarketContext context) {
        if (query == null || !context.isTrading()) {
            return query;
        }
        return query.replace("오늘", "지금");
    }

    private String normalizeQuery(String query) {
        String normalized = query == null ? null : query.strip();
        if (normalized == null || normalized.isEmpty()) {
            throw new CustomException(ErrorCode.INVALID_MESSAGE);
        }
        return normalized;
    }

    private String toTitle(String query) {
        return query.length() > TITLE_MAX_LENGTH ? query.substring(0, TITLE_MAX_LENGTH) : query;
    }

    /** AI sources(뉴스 근거 객체) 의 publisher 를 중복 제거해 ", " 로 잇는다. 없으면 null. */
    private String normalizeSource(List<ChatAiResponse.Source> sources) {
        if (sources == null || sources.isEmpty()) {
            return null;
        }
        List<String> names = sources.stream()
                .map(ChatAiResponse.Source::displayName)
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
        return names.isEmpty() ? null : String.join(", ", names);
    }
}
