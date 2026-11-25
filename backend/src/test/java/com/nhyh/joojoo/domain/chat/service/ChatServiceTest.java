package com.nhyh.joojoo.domain.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.chat.client.ChatAiClient;
import com.nhyh.joojoo.domain.chat.client.ChatAiRequest;
import com.nhyh.joojoo.domain.chat.client.ChatAiResponse;
import com.nhyh.joojoo.domain.chat.client.ChatAiResponse.Source;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    private static final long USER_ID = 7L;
    private static final UUID REQUEST_ID = UUID.fromString("b3f1c2a4-9d5e-4c11-8a7b-2f0e6d9a1c34");

    @Mock
    ChatConversationRepository conversationRepository;
    @Mock
    ChatMessageRepository messageRepository;
    @Mock
    ChatAiClient chatAiClient;
    @Mock
    ChatMarketContextProvider marketContextProvider;

    @InjectMocks
    ChatService chatService;

    @Test
    @DisplayName("conversationId 없이 접수하면 새 대화를 생성하고 질문을 title 로 저장한 뒤 신규 결과를 반환한다")
    void accept_newConversation_createsConversationWithTitle() {
        given(messageRepository.findByRequestId(REQUEST_ID)).willReturn(Optional.empty());
        ChatConversation savedConversation = mock(ChatConversation.class);
        given(savedConversation.getId()).willReturn(10L);
        given(conversationRepository.save(any(ChatConversation.class))).willReturn(savedConversation);
        ChatMessage savedUserMessage = mock(ChatMessage.class);
        given(savedUserMessage.getId()).willReturn(100L);
        given(messageRepository.save(any(ChatMessage.class))).willReturn(savedUserMessage);

        ChatAcceptResult result = chatService.accept(USER_ID,
                new ChatSendCommand(null, REQUEST_ID, "ROE가 높으면 좋은 건가요?"));

        assertThat(result.newConversation()).isTrue();
        assertThat(result.conversationId()).isEqualTo(10L);
        assertThat(result.userMessageId()).isEqualTo(100L);
        assertThat(result.isNewRequest()).isTrue();

        ArgumentCaptor<ChatConversation> conversationCaptor = ArgumentCaptor.forClass(ChatConversation.class);
        then(conversationRepository).should().save(conversationCaptor.capture());
        assertThat(conversationCaptor.getValue().getTitle()).isEqualTo("ROE가 높으면 좋은 건가요?");
        assertThat(conversationCaptor.getValue().getUserId()).isEqualTo(USER_ID);

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        then(messageRepository).should().save(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getRole()).isEqualTo(ChatMessageRole.USER);
        assertThat(messageCaptor.getValue().getRequestId()).isEqualTo(REQUEST_ID);
        then(chatAiClient).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("query 가 공백뿐이면 INVALID_MESSAGE 를 던지고 아무것도 저장하지 않는다")
    void accept_blankQuery_throwsInvalidMessage() {
        assertThatThrownBy(() -> chatService.accept(USER_ID, new ChatSendCommand(null, REQUEST_ID, "   ")))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_MESSAGE);

        then(messageRepository).shouldHaveNoInteractions();
        then(conversationRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("존재하지 않는 conversationId 로 접수하면 CONVERSATION_NOT_FOUND 를 던진다")
    void accept_conversationNotFound_throws() {
        given(messageRepository.findByRequestId(REQUEST_ID)).willReturn(Optional.empty());
        given(conversationRepository.findById(5L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> chatService.accept(USER_ID, new ChatSendCommand(5L, REQUEST_ID, "질문")))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CONVERSATION_NOT_FOUND);

        then(messageRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("본인 소유가 아닌 대화에 접수하면 CONVERSATION_ACCESS_DENIED 를 던진다")
    void accept_notOwner_throwsAccessDenied() {
        given(messageRepository.findByRequestId(REQUEST_ID)).willReturn(Optional.empty());
        ChatConversation conversation = mock(ChatConversation.class);
        given(conversation.getUserId()).willReturn(999L);
        given(conversationRepository.findById(5L)).willReturn(Optional.of(conversation));

        assertThatThrownBy(() -> chatService.accept(USER_ID, new ChatSendCommand(5L, REQUEST_ID, "질문")))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CONVERSATION_ACCESS_DENIED);

        then(messageRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("멱등: 동일 requestId 로 답변이 이미 있으면 AI 재호출 없이 기존 답변을 반환한다")
    void accept_duplicateWithAnswer_returnsExistingAnswer() {
        ChatMessage existingUser = mock(ChatMessage.class);
        given(existingUser.getChatConversationId()).willReturn(128L);
        given(existingUser.getId()).willReturn(5011L);
        given(messageRepository.findByRequestId(REQUEST_ID)).willReturn(Optional.of(existingUser));

        ChatMessage existingAnswer = mock(ChatMessage.class);
        Instant answeredAt = Instant.parse("2026-09-18T09:37:12Z");
        given(existingAnswer.getId()).willReturn(5012L);
        given(existingAnswer.getContent()).willReturn("ROE는 ...");
        given(existingAnswer.getSource()).willReturn("한국거래소");
        given(existingAnswer.getCreatedAt()).willReturn(answeredAt);
        given(messageRepository.findFirstByChatConversationIdAndRoleAndIdGreaterThanOrderByIdAsc(
                128L, ChatMessageRole.ASSISTANT, 5011L)).willReturn(Optional.of(existingAnswer));

        ChatAcceptResult result = chatService.accept(USER_ID, new ChatSendCommand(128L, REQUEST_ID, "질문"));

        assertThat(result.isNewRequest()).isFalse();
        assertThat(result.conversationId()).isEqualTo(128L);
        assertThat(result.userMessageId()).isEqualTo(5011L);
        ChatAnswer answer = result.existingAnswer();
        assertThat(answer).isNotNull();
        assertThat(answer.messageId()).isEqualTo(5012L);
        assertThat(answer.content()).isEqualTo("ROE는 ...");
        assertThat(answer.source()).isEqualTo("한국거래소");
        assertThat(answer.createdAt()).isEqualTo(answeredAt);

        then(conversationRepository).should(never()).save(any());
        then(messageRepository).should(never()).save(any());
        then(chatAiClient).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("멱등: 동일 requestId 이나 답변이 아직 없으면 inProgress 로 반환한다")
    void accept_duplicateInProgress_returnsInProgress() {
        ChatMessage existingUser = mock(ChatMessage.class);
        given(existingUser.getChatConversationId()).willReturn(128L);
        given(existingUser.getId()).willReturn(5011L);
        given(messageRepository.findByRequestId(REQUEST_ID)).willReturn(Optional.of(existingUser));
        given(messageRepository.findFirstByChatConversationIdAndRoleAndIdGreaterThanOrderByIdAsc(
                128L, ChatMessageRole.ASSISTANT, 5011L)).willReturn(Optional.empty());

        ChatAcceptResult result = chatService.accept(USER_ID, new ChatSendCommand(128L, REQUEST_ID, "질문"));

        assertThat(result.inProgress()).isTrue();
        assertThat(result.existingAnswer()).isNull();
        assertThat(result.isNewRequest()).isFalse();
    }

    @Test
    @DisplayName("generateAnswer 는 게임 시점을 실어 AI 를 호출하고 sources publisher 를 정규화해 ASSISTANT 를 저장한다")
    void generateAnswer_callsAiAndPersistsAssistant() {
        given(marketContextProvider.resolve())
                .willReturn(new MarketContext(LocalDate.of(2022, 6, 10), "CLOSED"));
        ChatAiResponse aiResponse = new ChatAiResponse("OK", "드래곤전자는 ...",
                // publisher(뉴스) + source_name(지식) 혼재: displayName 이 publisher 우선, 없으면 source_name
                List.of(new Source("머니투데이", null), new Source("머니투데이", null), new Source(null, " 한국경제 ")));
        given(chatAiClient.chat(any(ChatAiRequest.class))).willReturn(aiResponse);

        ChatMessage savedAssistant = mock(ChatMessage.class);
        Instant createdAt = Instant.parse("2026-09-18T09:37:12Z");
        given(savedAssistant.getId()).willReturn(5012L);
        given(savedAssistant.getContent()).willReturn("드래곤전자는 ...");
        given(savedAssistant.getSource()).willReturn("머니투데이, 한국경제");
        given(savedAssistant.getCreatedAt()).willReturn(createdAt);
        given(messageRepository.save(any(ChatMessage.class))).willReturn(savedAssistant);

        ChatAnswer answer = chatService.generateAnswer(128L, "드래곤전자 반도체 뉴스 알려줘");

        assertThat(answer.messageId()).isEqualTo(5012L);
        assertThat(answer.content()).isEqualTo("드래곤전자는 ...");
        assertThat(answer.createdAt()).isEqualTo(createdAt);

        ArgumentCaptor<ChatAiRequest> requestCaptor = ArgumentCaptor.forClass(ChatAiRequest.class);
        then(chatAiClient).should().chat(requestCaptor.capture());
        assertThat(requestCaptor.getValue().gameDate()).isEqualTo(LocalDate.of(2022, 6, 10));
        assertThat(requestCaptor.getValue().marketStatus()).isEqualTo("CLOSED");

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        then(messageRepository).should().save(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getRole()).isEqualTo(ChatMessageRole.ASSISTANT);
        // publisher 중복 제거 + trim 후 ", " 결합
        assertThat(messageCaptor.getValue().getSource()).isEqualTo("머니투데이, 한국경제");
        then(conversationRepository).should().touchUpdatedAt(eq(128L), eq(createdAt));
    }

    @Test
    @DisplayName("generateAnswer 에서 sources 가 비어 있으면 source 를 null 로 저장한다")
    void generateAnswer_emptySources_savesNullSource() {
        given(marketContextProvider.resolve())
                .willReturn(new MarketContext(LocalDate.of(2022, 6, 10), "TRADING"));
        given(chatAiClient.chat(any(ChatAiRequest.class)))
                .willReturn(new ChatAiResponse("OK", "답변", List.of()));
        given(messageRepository.save(any(ChatMessage.class))).willReturn(mock(ChatMessage.class));

        chatService.generateAnswer(128L, "질문");

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        then(messageRepository).should().save(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getSource()).isNull();
    }

    @Test
    @DisplayName("장중이면 AI 로 보내는 query 의 오늘을 지금으로 치환하고 게임 시점은 그대로 전달한다")
    void generateAnswer_trading_replacesTodayKeyword() {
        given(marketContextProvider.resolve())
                .willReturn(new MarketContext(LocalDate.of(2022, 6, 10), "TRADING"));
        given(chatAiClient.chat(any(ChatAiRequest.class)))
                .willReturn(new ChatAiResponse("OK", "답변", List.of()));
        given(messageRepository.save(any(ChatMessage.class))).willReturn(mock(ChatMessage.class));

        chatService.generateAnswer(128L, "오늘 시장 상황은 어때");

        ArgumentCaptor<ChatAiRequest> requestCaptor = ArgumentCaptor.forClass(ChatAiRequest.class);
        then(chatAiClient).should().chat(requestCaptor.capture());
        assertThat(requestCaptor.getValue().query()).isEqualTo("지금 시장 상황은 어때");
        // 치환은 질문 문구에만 적용하고 게임 시점 자체는 건드리지 않는다.
        assertThat(requestCaptor.getValue().gameDate()).isEqualTo(LocalDate.of(2022, 6, 10));
        assertThat(requestCaptor.getValue().marketStatus()).isEqualTo("TRADING");
    }

    @Test
    @DisplayName("장중이 아니면 query 의 오늘을 치환하지 않고 원문 그대로 AI 로 보낸다")
    void generateAnswer_marketClosed_keepsTodayKeyword() {
        given(marketContextProvider.resolve())
                .willReturn(new MarketContext(LocalDate.of(2022, 6, 10), "CLOSED"));
        given(chatAiClient.chat(any(ChatAiRequest.class)))
                .willReturn(new ChatAiResponse("OK", "답변", List.of()));
        given(messageRepository.save(any(ChatMessage.class))).willReturn(mock(ChatMessage.class));

        chatService.generateAnswer(128L, "오늘 시장 상황은 어때");

        ArgumentCaptor<ChatAiRequest> requestCaptor = ArgumentCaptor.forClass(ChatAiRequest.class);
        then(chatAiClient).should().chat(requestCaptor.capture());
        assertThat(requestCaptor.getValue().query()).isEqualTo("오늘 시장 상황은 어때");
    }

    @Test
    @DisplayName("장중이어도 오늘이 포함되지 않은 query 는 원문 그대로 AI 로 보낸다")
    void generateAnswer_tradingWithoutTodayKeyword_keepsQuery() {
        given(marketContextProvider.resolve())
                .willReturn(new MarketContext(LocalDate.of(2022, 6, 10), "TRADING"));
        given(chatAiClient.chat(any(ChatAiRequest.class)))
                .willReturn(new ChatAiResponse("OK", "답변", List.of()));
        given(messageRepository.save(any(ChatMessage.class))).willReturn(mock(ChatMessage.class));

        chatService.generateAnswer(128L, "드래곤전자 뉴스 알려줘");

        ArgumentCaptor<ChatAiRequest> requestCaptor = ArgumentCaptor.forClass(ChatAiRequest.class);
        then(chatAiClient).should().chat(requestCaptor.capture());
        assertThat(requestCaptor.getValue().query()).isEqualTo("드래곤전자 뉴스 알려줘");
    }

    @Test
    @DisplayName("오늘이 포함된 질문을 접수해도 USER 메시지와 대화 title 은 원문 그대로 저장한다")
    void accept_todayKeyword_persistsOriginalQuery() {
        given(messageRepository.findByRequestId(REQUEST_ID)).willReturn(Optional.empty());
        ChatConversation savedConversation = mock(ChatConversation.class);
        given(savedConversation.getId()).willReturn(10L);
        given(conversationRepository.save(any(ChatConversation.class))).willReturn(savedConversation);
        given(messageRepository.save(any(ChatMessage.class))).willReturn(mock(ChatMessage.class));

        chatService.accept(USER_ID, new ChatSendCommand(null, REQUEST_ID, "오늘 시장 상황은 어때"));

        ArgumentCaptor<ChatConversation> conversationCaptor = ArgumentCaptor.forClass(ChatConversation.class);
        then(conversationRepository).should().save(conversationCaptor.capture());
        assertThat(conversationCaptor.getValue().getTitle()).isEqualTo("오늘 시장 상황은 어때");

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        then(messageRepository).should().save(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getContent()).isEqualTo("오늘 시장 상황은 어때");
    }

    @Test
    @DisplayName("generateAnswer 는 AI 가 NO_DATA 를 반환해도 answer 를 그대로 ASSISTANT 로 저장하고 반환한다")
    void generateAnswer_noDataStatus_persistsGuidanceAnswer() {
        given(marketContextProvider.resolve())
                .willReturn(new MarketContext(LocalDate.of(2022, 6, 10), "CLOSED"));
        // 근거를 찾지 못했다는 안내도 AI 가 answer 로 내려주는 정상 응답이므로 사용자에게 그대로 전달한다.
        String guidance = "현재 게임 시점에서 질문과 관련된 뉴스를 확인하기 어렵습니다.";
        given(chatAiClient.chat(any(ChatAiRequest.class)))
                .willReturn(new ChatAiResponse("NO_DATA", guidance, List.of()));

        ChatMessage savedAssistant = mock(ChatMessage.class);
        Instant createdAt = Instant.parse("2026-09-23T00:04:31Z");
        given(savedAssistant.getId()).willReturn(5013L);
        given(savedAssistant.getContent()).willReturn(guidance);
        given(savedAssistant.getCreatedAt()).willReturn(createdAt);
        given(messageRepository.save(any(ChatMessage.class))).willReturn(savedAssistant);

        ChatAnswer answer = chatService.generateAnswer(128L, "오늘 시장 상황은 어때");

        assertThat(answer.content()).isEqualTo(guidance);

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        then(messageRepository).should().save(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getRole()).isEqualTo(ChatMessageRole.ASSISTANT);
        assertThat(messageCaptor.getValue().getContent()).isEqualTo(guidance);
        then(conversationRepository).should().touchUpdatedAt(eq(128L), eq(createdAt));
    }

    @Test
    @DisplayName("generateAnswer 에서 AI 호출이 실패하면 CHATBOT_UNAVAILABLE 이 전파되고 답변을 저장하지 않는다")
    void generateAnswer_aiFails_propagatesChatbotUnavailable() {
        given(marketContextProvider.resolve())
                .willReturn(new MarketContext(LocalDate.of(2022, 6, 10), "CLOSED"));
        given(chatAiClient.chat(any(ChatAiRequest.class)))
                .willThrow(new CustomException(ErrorCode.CHATBOT_UNAVAILABLE));

        assertThatThrownBy(() -> chatService.generateAnswer(128L, "질문"))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CHATBOT_UNAVAILABLE);

        then(messageRepository).should(never()).save(any());
        then(conversationRepository).should(never()).touchUpdatedAt(any(), any());
    }
}
