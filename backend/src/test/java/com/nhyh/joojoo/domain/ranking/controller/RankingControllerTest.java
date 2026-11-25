package com.nhyh.joojoo.domain.ranking.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nhyh.joojoo.domain.ranking.dto.RankingPreviewResponse;
import com.nhyh.joojoo.domain.ranking.service.RankingQueryService;
import com.nhyh.joojoo.global.auth.CurrentUserId;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.exception.GlobalExceptionHandler;
import java.math.BigDecimal;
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

class RankingControllerTest {

    private static final long AUTH_USER_ID = 7L;

    private MockMvc mockMvc;
    private RankingQueryService rankingQueryService;

    @BeforeEach
    void setUp() {
        rankingQueryService = Mockito.mock(RankingQueryService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new RankingController(rankingQueryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new CurrentUserIdStub(AUTH_USER_ID))
                .build();
    }

    @Test
    @DisplayName("성공 시 200과 수익률 랭킹 미리보기를 반환하고 현재 userId·limit로 서비스를 호출한다")
    void getTopRankings_success() throws Exception {
        RankingPreviewResponse response = new RankingPreviewResponse(List.of(
                new RankingPreviewResponse.Item(1, 2L, "투자왕", new BigDecimal("56.78")),
                new RankingPreviewResponse.Item(2, 1L, "고수투자자", new BigDecimal("43.21"))));
        given(rankingQueryService.getReturnRatePreview(eq(AUTH_USER_ID), eq(5))).willReturn(response);

        mockMvc.perform(get("/api/v1/rankings/top?limit=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value(200))
                .andExpect(jsonPath("$.message").value("수익률 랭킹 조회에 성공했습니다."))
                .andExpect(jsonPath("$.data.rankings[0].rank").value(1))
                .andExpect(jsonPath("$.data.rankings[0].characterId").value(2))
                .andExpect(jsonPath("$.data.rankings[0].nickname").value("투자왕"))
                .andExpect(jsonPath("$.data.rankings[0].returnRate").value(56.78));
    }

    @Test
    @DisplayName("limit이 없으면 기본값 5로 서비스를 호출한다")
    void getTopRankings_usesDefaultLimit() throws Exception {
        given(rankingQueryService.getReturnRatePreview(eq(AUTH_USER_ID), eq(5)))
                .willReturn(new RankingPreviewResponse(List.of()));

        mockMvc.perform(get("/api/v1/rankings/top"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rankings").isArray());

        then(rankingQueryService).should().getReturnRatePreview(AUTH_USER_ID, 5);
    }

    @Test
    @DisplayName("limit이 1 미만이거나 100 초과면 400 INVALID_LIMIT (서비스 미호출)")
    void getTopRankings_invalidLimit() throws Exception {
        mockMvc.perform(get("/api/v1/rankings/top?limit=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_LIMIT"));

        mockMvc.perform(get("/api/v1/rankings/top?limit=101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_LIMIT"));

        then(rankingQueryService).should(never()).getReturnRatePreview(any(), anyInt());
    }

    @Test
    @DisplayName("랭킹 스냅샷이 준비되지 않았으면 409 RANKING_NOT_READY")
    void getTopRankings_notReady() throws Exception {
        given(rankingQueryService.getReturnRatePreview(eq(AUTH_USER_ID), eq(5)))
                .willThrow(new CustomException(ErrorCode.RANKING_NOT_READY));

        mockMvc.perform(get("/api/v1/rankings/top"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("RANKING_NOT_READY"));
    }

    /** standaloneSetup 환경에서 @CurrentUserId Long 파라미터에 고정 userId를 주입한다. */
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
