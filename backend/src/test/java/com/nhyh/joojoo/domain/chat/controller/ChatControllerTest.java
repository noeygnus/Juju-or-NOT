package com.nhyh.joojoo.domain.chat.controller;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nhyh.joojoo.domain.chat.dto.ConversationDetail;
import com.nhyh.joojoo.domain.chat.dto.ConversationMessage;
import com.nhyh.joojoo.domain.chat.dto.ConversationSummary;
import com.nhyh.joojoo.domain.chat.entity.ChatMessageRole;
import com.nhyh.joojoo.domain.chat.service.ChatCommandService;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.exception.GlobalExceptionHandler;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

class ChatControllerTest {

    private static final long AUTH_USER_ID = 7L;

    private MockMvc mockMvc;
    private ChatCommandService chatCommandService;

    @BeforeEach
    void setUp() {
        chatCommandService = Mockito.mock(ChatCommandService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ChatController(chatCommandService))
                .setControllerAdvice(new GlobalExceptionHandler())
                // @CurrentUserId Long userId 는 시큐리티 컨텍스트 없이 해석되지 않으므로,
                // 단위 테스트에서는 고정 userId 를 주입하는 리졸버로 대체한다.
                .setCustomArgumentResolvers(new CurrentUserIdStub(AUTH_USER_ID))
                .build();
    }

    @Test
    @DisplayName("대화 목록 조회 성공 시 200과 대화 배열을 공용 응답 포맷으로 반환한다")
    void 대화_목록_조회_성공_시_200과_배열을_반환한다() throws Exception {
        given(chatCommandService.getConversations(eq(AUTH_USER_ID), isNull()))
                .willReturn(List.of(
                        new ConversationSummary(128L, "ROE가 높으면 좋은 건가요?",
                                Instant.parse("2026-09-18T09:37:00Z"), Instant.parse("2026-09-18T09:37:12Z")),
                        new ConversationSummary(127L, "PER이 뭐예요?",
                                Instant.parse("2026-09-18T09:20:00Z"), Instant.parse("2026-09-18T09:20:41Z"))));

        mockMvc.perform(get("/api/v1/chat/conversations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("대화 목록 조회 성공"))
                .andExpect(jsonPath("$.data[0].conversationId").value(128))
                .andExpect(jsonPath("$.data[0].title").value("ROE가 높으면 좋은 건가요?"))
                .andExpect(jsonPath("$.data[1].conversationId").value(127));
    }

    @Test
    @DisplayName("limit 을 지정하지 않으면 null 로 서비스를 호출한다")
    void limit_미지정_시_null로_서비스를_호출한다() throws Exception {
        given(chatCommandService.getConversations(eq(AUTH_USER_ID), isNull())).willReturn(List.of());

        mockMvc.perform(get("/api/v1/chat/conversations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());

        then(chatCommandService).should().getConversations(AUTH_USER_ID, null);
    }

    @Test
    @DisplayName("limit 을 지정하면 그 값 그대로 서비스에 전달한다")
    void limit_지정_시_그대로_서비스에_전달한다() throws Exception {
        given(chatCommandService.getConversations(eq(AUTH_USER_ID), eq(5))).willReturn(List.of());

        mockMvc.perform(get("/api/v1/chat/conversations?limit=5"))
                .andExpect(status().isOk());

        then(chatCommandService).should().getConversations(AUTH_USER_ID, 5);
    }

    @Test
    @DisplayName("대화 상세 조회 성공 시 200과 대화 정보·메시지 배열을 공용 응답 포맷으로 반환한다")
    void 대화_상세_조회_성공_시_200과_메시지를_반환한다() throws Exception {
        given(chatCommandService.getConversationDetail(eq(AUTH_USER_ID), eq(128L)))
                .willReturn(new ConversationDetail(128L, "ROE가 높으면 좋은 건가요?", List.of(
                        new ConversationMessage(5011L, ChatMessageRole.USER, "ROE가 높으면 좋은 건가요?",
                                null, Instant.parse("2026-09-18T09:37:00Z")),
                        new ConversationMessage(5012L, ChatMessageRole.ASSISTANT, "ROE(자기자본이익률)는 ...",
                                "한국거래소, 금융감독원", Instant.parse("2026-09-18T09:37:12Z")))));

        mockMvc.perform(get("/api/v1/chat/conversations/128/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("대화 상세 조회 성공"))
                .andExpect(jsonPath("$.data.conversationId").value(128))
                .andExpect(jsonPath("$.data.title").value("ROE가 높으면 좋은 건가요?"))
                .andExpect(jsonPath("$.data.messages[0].messageId").value(5011))
                .andExpect(jsonPath("$.data.messages[0].role").value("USER"))
                .andExpect(jsonPath("$.data.messages[0].source").doesNotExist())
                .andExpect(jsonPath("$.data.messages[1].role").value("ASSISTANT"))
                .andExpect(jsonPath("$.data.messages[1].source").value("한국거래소, 금융감독원"));
    }

    @Test
    @DisplayName("메시지가 없는 대화는 messages 를 빈 배열로 반환한다")
    void 메시지가_없는_대화는_빈_배열을_반환한다() throws Exception {
        given(chatCommandService.getConversationDetail(eq(AUTH_USER_ID), eq(128L)))
                .willReturn(new ConversationDetail(128L, "빈 대화", List.of()));

        mockMvc.perform(get("/api/v1/chat/conversations/128/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.messages").isArray())
                .andExpect(jsonPath("$.data.messages").isEmpty());
    }

    @Test
    @DisplayName("존재하지 않는 대화 조회 시 404와 CONVERSATION_NOT_FOUND 를 반환한다")
    void 존재하지_않는_대화_조회_시_404를_반환한다() throws Exception {
        given(chatCommandService.getConversationDetail(eq(AUTH_USER_ID), eq(999L)))
                .willThrow(new CustomException(ErrorCode.CONVERSATION_NOT_FOUND));

        mockMvc.perform(get("/api/v1/chat/conversations/999/messages"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("CONVERSATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("타인 소유 대화 조회 시 403과 CONVERSATION_ACCESS_DENIED 를 반환한다")
    void 타인_소유_대화_조회_시_403을_반환한다() throws Exception {
        given(chatCommandService.getConversationDetail(eq(AUTH_USER_ID), eq(500L)))
                .willThrow(new CustomException(ErrorCode.CONVERSATION_ACCESS_DENIED));

        mockMvc.perform(get("/api/v1/chat/conversations/500/messages"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CONVERSATION_ACCESS_DENIED"));
    }

    @Test
    @DisplayName("대화 전체 삭제 성공 시 200과 deletedCount 를 공용 응답 포맷으로 반환한다")
    void 대화_전체_삭제_성공_시_200과_deletedCount를_반환한다() throws Exception {
        given(chatCommandService.deleteAllConversations(eq(AUTH_USER_ID))).willReturn(5);

        mockMvc.perform(delete("/api/v1/chat/conversations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("대화 전체 삭제 성공"))
                .andExpect(jsonPath("$.data.deletedCount").value(5));

        then(chatCommandService).should().deleteAllConversations(AUTH_USER_ID);
    }

    @Test
    @DisplayName("삭제할 대화가 없어도 200과 deletedCount 0 을 반환한다")
    void 삭제할_대화가_없어도_200과_0을_반환한다() throws Exception {
        given(chatCommandService.deleteAllConversations(eq(AUTH_USER_ID))).willReturn(0);

        mockMvc.perform(delete("/api/v1/chat/conversations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deletedCount").value(0));
    }

    @Test
    @DisplayName("대화 삭제 성공 시 200과 삭제한 conversationId 를 공용 응답 포맷으로 반환한다")
    void 대화_삭제_성공_시_200과_conversationId를_반환한다() throws Exception {
        given(chatCommandService.deleteConversation(eq(AUTH_USER_ID), eq(128L))).willReturn(128L);

        mockMvc.perform(delete("/api/v1/chat/conversations/128"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("대화 삭제 성공"))
                .andExpect(jsonPath("$.data.conversationId").value(128));

        then(chatCommandService).should().deleteConversation(AUTH_USER_ID, 128L);
    }

    @Test
    @DisplayName("존재하지 않는 대화 삭제 시 404와 CONVERSATION_NOT_FOUND 를 반환한다")
    void 존재하지_않는_대화_삭제_시_404를_반환한다() throws Exception {
        given(chatCommandService.deleteConversation(eq(AUTH_USER_ID), eq(999L)))
                .willThrow(new CustomException(ErrorCode.CONVERSATION_NOT_FOUND));

        mockMvc.perform(delete("/api/v1/chat/conversations/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("CONVERSATION_NOT_FOUND"));
    }

    @Test
    @DisplayName("타인 소유 대화 삭제 시 403과 CONVERSATION_ACCESS_DENIED 를 반환한다")
    void 타인_소유_대화_삭제_시_403을_반환한다() throws Exception {
        given(chatCommandService.deleteConversation(eq(AUTH_USER_ID), eq(500L)))
                .willThrow(new CustomException(ErrorCode.CONVERSATION_ACCESS_DENIED));

        mockMvc.perform(delete("/api/v1/chat/conversations/500"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("CONVERSATION_ACCESS_DENIED"));
    }

    /**
     * standaloneSetup 환경에서 @CurrentUserId Long 파라미터에 고정 userId를 주입한다.
     */
    private record CurrentUserIdStub(Long userId) implements HandlerMethodArgumentResolver {

        @Override
        public boolean supportsParameter(MethodParameter parameter) {
            return parameter.hasParameterAnnotation(CurrentUserId.class)
                    && parameter.getParameterType().equals(Long.class);
        }

        @Override
        public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                      NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
            return userId;
        }
    }
}
