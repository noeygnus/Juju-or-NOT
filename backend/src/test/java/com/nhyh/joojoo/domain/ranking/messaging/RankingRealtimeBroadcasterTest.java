package com.nhyh.joojoo.domain.ranking.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.ranking.dto.RankingBroadcastResponse;
import com.nhyh.joojoo.domain.ranking.service.RankingSnapshotService;
import com.nhyh.joojoo.domain.ranking.service.RankingSnapshotService.RankingBoardRow;
import com.nhyh.joojoo.global.game.GameClock;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class RankingRealtimeBroadcasterTest {

    @Mock
    RankingSnapshotService rankingSnapshotService;
    @Mock
    SimpMessagingTemplate messagingTemplate;
    @Mock
    GameClock gameClock;

    @InjectMocks
    RankingRealtimeBroadcaster broadcaster;

    @Captor
    ArgumentCaptor<RankingBroadcastResponse> payloadCaptor;

    @Test
    @DisplayName("전체 보드를 /topic/rankings/return-rate 로 발행하고 수익률은 소수 2자리로 반올림한다")
    void broadcast_sendsBoardWithRoundedRate() {
        given(gameClock.now()).willReturn(ZonedDateTime.now(ZoneOffset.UTC));
        given(rankingSnapshotService.computeReturnRateBoard()).willReturn(List.of(
                new RankingBoardRow(22L, "이번", 500L, new BigDecimal("56.7849"), 2, 1),
                new RankingBoardRow(11L, "일번", 300L, new BigDecimal("43.2150"), 1, 2)));

        broadcaster.broadcast();

        then(messagingTemplate).should()
                .convertAndSend(eq("/topic/rankings/return-rate"), payloadCaptor.capture());
        RankingBroadcastResponse payload = payloadCaptor.getValue();
        assertThat(payload.rankings()).extracting(RankingBroadcastResponse.Item::nickname)
                .containsExactly("이번", "일번");
        assertThat(payload.rankings().get(0).returnRate()).isEqualByComparingTo(new BigDecimal("56.78"));
        assertThat(payload.rankings().get(1).returnRate()).isEqualByComparingTo(new BigDecimal("43.22"));
        // 프론트가 손익 기준 정렬도 할 수 있도록 두 순위를 모두 담는다.
        assertThat(payload.rankings().get(0).profitRank()).isEqualTo(2);
        assertThat(payload.rankings().get(0).returnRateRank()).isEqualTo(1);
    }

    @Test
    @DisplayName("실거래 유저가 없어 보드가 비면 발행하지 않는다")
    void broadcast_skipsWhenEmpty() {
        given(rankingSnapshotService.computeReturnRateBoard()).willReturn(List.of());

        broadcaster.broadcast();

        then(messagingTemplate).should(never()).convertAndSend(any(String.class), any(Object.class));
    }
}
