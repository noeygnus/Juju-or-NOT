package com.nhyh.joojoo.domain.ranking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.ranking.dto.RankingPreviewResponse;
import com.nhyh.joojoo.domain.ranking.dto.RankingType;
import com.nhyh.joojoo.domain.ranking.store.RankingStore;
import com.nhyh.joojoo.domain.ranking.store.RankingStore.RankingPage;
import com.nhyh.joojoo.domain.ranking.store.RankingStore.RankingRow;
import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
import com.nhyh.joojoo.global.game.GameClock;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RankingQueryServiceTest {

    @Mock
    RankingStore rankingStore;
    @Mock
    ActiveUserGuard activeUserGuard;
    @Mock
    GameClock gameClock;

    @InjectMocks
    RankingQueryService rankingQueryService;

    @Test
    @DisplayName("누적 수익률(RETURN_RATE) 상위 limit명을 순위 오름차순으로 반환하고 수익률은 소수 2자리로 반올림한다")
    void getReturnRatePreview_returnsTopByReturnRate() {
        given(rankingStore.hasData()).willReturn(true);
        given(rankingStore.getRankings(RankingType.RETURN_RATE, null, 0, 2)).willReturn(page(
                new RankingRow(1, 2L, "투자왕", 5_000_000L, new BigDecimal("56.7849")),
                new RankingRow(2, 1L, "고수투자자", 4_000_000L, new BigDecimal("43.2150"))));

        RankingPreviewResponse result = rankingQueryService.getReturnRatePreview(7L, 2);

        assertThat(result.rankings()).extracting(RankingPreviewResponse.Item::rank)
                .containsExactly(1, 2);
        RankingPreviewResponse.Item first = result.rankings().get(0);
        assertThat(first.characterId()).isEqualTo(2L);
        assertThat(first.nickname()).isEqualTo("투자왕");
        assertThat(first.returnRate()).isEqualByComparingTo(new BigDecimal("56.78"));
        assertThat(result.rankings().get(1).returnRate()).isEqualByComparingTo(new BigDecimal("43.22"));
    }

    @Test
    @DisplayName("랭킹 대상 사용자가 없으면 빈 배열을 반환한다(오류 아님)")
    void getReturnRatePreview_emptyWhenNoUsers() {
        given(rankingStore.hasData()).willReturn(true);
        given(rankingStore.getRankings(RankingType.RETURN_RATE, null, 0, 5)).willReturn(page());

        RankingPreviewResponse result = rankingQueryService.getReturnRatePreview(7L, 5);

        assertThat(result.rankings()).isEmpty();
    }

    @Test
    @DisplayName("스냅샷이 아직 없으면 RANKING_NOT_READY 예외를 던진다")
    void getReturnRatePreview_notReady() {
        given(rankingStore.hasData()).willReturn(false);

        assertThatThrownBy(() -> rankingQueryService.getReturnRatePreview(7L, 5))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.RANKING_NOT_READY);

        then(rankingStore).should(never()).getRankings(any(), any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("비활성 사용자면 스냅샷을 조회하지 않고 USER_NOT_ACTIVE 예외를 전파한다")
    void getReturnRatePreview_guardFirst() {
        given(activeUserGuard.requireActive(7L))
                .willThrow(new CustomException(ErrorCode.USER_NOT_ACTIVE));

        assertThatThrownBy(() -> rankingQueryService.getReturnRatePreview(7L, 5))
                .isInstanceOf(CustomException.class)
                .extracting(e -> ((CustomException) e).getErrorCode())
                .isEqualTo(ErrorCode.USER_NOT_ACTIVE);

        then(rankingStore).should(never()).hasData();
    }

    private RankingPage page(RankingRow... rows) {
        List<RankingRow> list = List.of(rows);
        return new RankingPage(list, 0, list.size(), 1, list.size());
    }
}
