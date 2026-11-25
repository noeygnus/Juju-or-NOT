package com.nhyh.joojoo.domain.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.chat.dto.ConversationDetail;
import com.nhyh.joojoo.domain.chat.dto.ConversationMessage;
import com.nhyh.joojoo.domain.chat.dto.ConversationSummary;
import com.nhyh.joojoo.domain.chat.entity.ChatConversation;
import com.nhyh.joojoo.domain.chat.entity.ChatMessage;
import com.nhyh.joojoo.domain.chat.entity.ChatMessageRole;
import com.nhyh.joojoo.domain.chat.repository.ChatConversationRepository;
import com.nhyh.joojoo.domain.chat.repository.ChatMessageRepository;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ChatCommandServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long OTHER_USER_ID = 99L;
    private static final Long CONVERSATION_ID = 128L;

    @Mock
    ChatConversationRepository conversationRepository;

    @Mock
    ChatMessageRepository chatMessageRepository;

    @InjectMocks
    ChatCommandService chatCommandService;

    @Test
    @DisplayName("limit 을 지정하면 PageRequest 로 해당 개수만 조회하고 요약 DTO 로 변환한다")
    void limit_지정_시_PageRequest로_해당_개수를_조회한다() {
        ChatConversation first = conversation(128L, "ROE가 높으면 좋은 건가요?");
        ChatConversation second = conversation(127L, "PER이 뭐예요?");
        given(conversationRepository.findByUserIdOrderByUpdatedAtDesc(eq(USER_ID), eq(PageRequest.of(0, 2))))
                .willReturn(List.of(first, second));

        List<ConversationSummary> result = chatCommandService.getConversations(USER_ID, 2);

        assertThat(result).hasSize(2)
                .extracting(ConversationSummary::conversationId)
                .containsExactly(128L, 127L);
        assertThat(result.get(0).title()).isEqualTo("ROE가 높으면 좋은 건가요?");
        then(conversationRepository).should()
                .findByUserIdOrderByUpdatedAtDesc(eq(USER_ID), eq(PageRequest.of(0, 2)));
    }

    @Test
    @DisplayName("limit 을 지정하지 않으면 전체(Unpaged)로 조회한다")
    void limit_미지정이면_전체를_Unpaged로_조회한다() {
        given(conversationRepository.findByUserIdOrderByUpdatedAtDesc(eq(USER_ID), eq(Pageable.unpaged())))
                .willReturn(List.of(conversation(128L, "ROE가 높으면 좋은 건가요?")));

        List<ConversationSummary> result = chatCommandService.getConversations(USER_ID, null);

        assertThat(result).hasSize(1);
        then(conversationRepository).should()
                .findByUserIdOrderByUpdatedAtDesc(eq(USER_ID), eq(Pageable.unpaged()));
    }

    @Test
    @DisplayName("limit 이 0 이하이면 전체(Unpaged)로 조회한다")
    void limit_이_0이하이면_전체를_Unpaged로_조회한다() {
        given(conversationRepository.findByUserIdOrderByUpdatedAtDesc(eq(USER_ID), eq(Pageable.unpaged())))
                .willReturn(List.of());

        chatCommandService.getConversations(USER_ID, 0);

        then(conversationRepository).should()
                .findByUserIdOrderByUpdatedAtDesc(eq(USER_ID), eq(Pageable.unpaged()));
    }

    @Test
    @DisplayName("대화가 없으면 빈 배열을 반환한다")
    void 대화가_없으면_빈_배열을_반환한다() {
        given(conversationRepository.findByUserIdOrderByUpdatedAtDesc(eq(USER_ID), eq(Pageable.unpaged())))
                .willReturn(List.of());

        List<ConversationSummary> result = chatCommandService.getConversations(USER_ID, null);

        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("본인 대화를 조회하면 메시지를 시간순으로 담은 상세 정보를 반환한다")
    void 본인_대화_상세_조회_시_메시지를_시간순으로_반환한다() {
        ChatConversation conversation = conversation(CONVERSATION_ID, "ROE가 높으면 좋은 건가요?", USER_ID);
        ChatMessage userMessage = userMessage(5011L, "ROE가 높으면 좋은 건가요?",
                Instant.parse("2026-09-18T09:37:00Z"));
        ChatMessage assistantMessage = assistantMessage(5012L, "ROE(자기자본이익률)는 ...", "한국거래소, 금융감독원",
                Instant.parse("2026-09-18T09:37:12Z"));
        given(conversationRepository.findById(CONVERSATION_ID)).willReturn(Optional.of(conversation));
        given(chatMessageRepository.findByChatConversationIdOrderByCreatedAtAscIdAsc(CONVERSATION_ID))
                .willReturn(List.of(userMessage, assistantMessage));

        ConversationDetail result = chatCommandService.getConversationDetail(USER_ID, CONVERSATION_ID);

        assertThat(result.conversationId()).isEqualTo(CONVERSATION_ID);
        assertThat(result.title()).isEqualTo("ROE가 높으면 좋은 건가요?");
        assertThat(result.messages())
                .extracting(ConversationMessage::messageId)
                .containsExactly(5011L, 5012L);
        ConversationMessage first = result.messages().get(0);
        assertThat(first.role()).isEqualTo(ChatMessageRole.USER);
        assertThat(first.source()).isNull();
        ConversationMessage second = result.messages().get(1);
        assertThat(second.role()).isEqualTo(ChatMessageRole.ASSISTANT);
        assertThat(second.source()).isEqualTo("한국거래소, 금융감독원");
    }

    @Test
    @DisplayName("메시지가 없는 대화를 조회하면 messages 는 빈 배열이다")
    void 메시지가_없는_대화_조회_시_빈_배열을_반환한다() {
        ChatConversation conversation = conversation(CONVERSATION_ID, "빈 대화", USER_ID);
        given(conversationRepository.findById(CONVERSATION_ID)).willReturn(Optional.of(conversation));
        given(chatMessageRepository.findByChatConversationIdOrderByCreatedAtAscIdAsc(CONVERSATION_ID))
                .willReturn(List.of());

        ConversationDetail result = chatCommandService.getConversationDetail(USER_ID, CONVERSATION_ID);

        assertThat(result.messages()).isEmpty();
    }

    @Test
    @DisplayName("존재하지 않는 대화를 조회하면 CONVERSATION_NOT_FOUND 예외를 던진다")
    void 존재하지_않는_대화_조회_시_예외를_던진다() {
        given(conversationRepository.findById(CONVERSATION_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> chatCommandService.getConversationDetail(USER_ID, CONVERSATION_ID))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CONVERSATION_NOT_FOUND);
        then(chatMessageRepository).should(never())
                .findByChatConversationIdOrderByCreatedAtAscIdAsc(any());
    }

    @Test
    @DisplayName("타인 소유 대화를 조회하면 CONVERSATION_ACCESS_DENIED 예외를 던지고 메시지를 조회하지 않는다")
    void 타인_소유_대화_조회_시_예외를_던진다() {
        ChatConversation conversation = conversation(CONVERSATION_ID, "남의 대화", OTHER_USER_ID);
        given(conversationRepository.findById(CONVERSATION_ID)).willReturn(Optional.of(conversation));

        assertThatThrownBy(() -> chatCommandService.getConversationDetail(USER_ID, CONVERSATION_ID))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CONVERSATION_ACCESS_DENIED);
        then(chatMessageRepository).should(never())
                .findByChatConversationIdOrderByCreatedAtAscIdAsc(any());
    }

    @Test
    @DisplayName("본인 소유 대화를 삭제하면 대화를 삭제하고 conversationId 를 반환한다")
    void 본인_소유_대화_삭제_시_삭제하고_id를_반환한다() {
        ChatConversation conversation = conversation(CONVERSATION_ID, "내 대화", USER_ID);
        given(conversationRepository.findById(CONVERSATION_ID)).willReturn(Optional.of(conversation));

        Long result = chatCommandService.deleteConversation(USER_ID, CONVERSATION_ID);

        assertThat(result).isEqualTo(CONVERSATION_ID);
        then(conversationRepository).should().delete(conversation);
    }

    @Test
    @DisplayName("존재하지 않는 대화를 삭제하면 CONVERSATION_NOT_FOUND 를 던지고 삭제하지 않는다")
    void 존재하지_않는_대화_삭제_시_예외를_던진다() {
        given(conversationRepository.findById(CONVERSATION_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> chatCommandService.deleteConversation(USER_ID, CONVERSATION_ID))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CONVERSATION_NOT_FOUND);
        then(conversationRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("타인 소유 대화를 삭제하면 CONVERSATION_ACCESS_DENIED 를 던지고 삭제하지 않는다")
    void 타인_소유_대화_삭제_시_예외를_던진다() {
        ChatConversation conversation = conversation(CONVERSATION_ID, "남의 대화", OTHER_USER_ID);
        given(conversationRepository.findById(CONVERSATION_ID)).willReturn(Optional.of(conversation));

        assertThatThrownBy(() -> chatCommandService.deleteConversation(USER_ID, CONVERSATION_ID))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.CONVERSATION_ACCESS_DENIED);
        then(conversationRepository).should(never()).delete(any());
    }

    @Test
    @DisplayName("본인 대화가 여러 개면 삭제된 대화 수를 deletedCount 로 반환한다")
    void 전체_삭제_시_삭제된_대화_수를_반환한다() {
        given(conversationRepository.deleteByUserId(USER_ID)).willReturn(5);

        int result = chatCommandService.deleteAllConversations(USER_ID);

        assertThat(result).isEqualTo(5);
        then(conversationRepository).should().deleteByUserId(USER_ID);
    }

    @Test
    @DisplayName("삭제할 대화가 없으면 0 을 반환한다")
    void 전체_삭제_대상이_없으면_0을_반환한다() {
        given(conversationRepository.deleteByUserId(USER_ID)).willReturn(0);

        int result = chatCommandService.deleteAllConversations(USER_ID);

        assertThat(result).isZero();
        then(conversationRepository).should().deleteByUserId(USER_ID);
    }

    private ChatConversation conversation(Long id, String title) {
        return conversation(id, title, USER_ID);
    }

    private ChatConversation conversation(Long id, String title, Long ownerId) {
        ChatConversation conversation = ChatConversation.create(ownerId, title);
        ReflectionTestUtils.setField(conversation, "id", id);
        ReflectionTestUtils.setField(conversation, "createdAt", Instant.parse("2026-09-18T09:37:00Z"));
        ReflectionTestUtils.setField(conversation, "updatedAt", Instant.parse("2026-09-18T09:37:12Z"));
        return conversation;
    }

    private ChatMessage userMessage(Long id, String content, Instant createdAt) {
        ChatMessage message = ChatMessage.userMessage(CONVERSATION_ID, content, UUID.randomUUID());
        ReflectionTestUtils.setField(message, "id", id);
        ReflectionTestUtils.setField(message, "createdAt", createdAt);
        return message;
    }

    private ChatMessage assistantMessage(Long id, String content, String source, Instant createdAt) {
        ChatMessage message = ChatMessage.assistantMessage(CONVERSATION_ID, content, source);
        ReflectionTestUtils.setField(message, "id", id);
        ReflectionTestUtils.setField(message, "createdAt", createdAt);
        return message;
    }
}
