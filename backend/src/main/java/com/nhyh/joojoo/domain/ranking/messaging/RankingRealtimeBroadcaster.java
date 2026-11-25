package com.nhyh.joojoo.domain.ranking.messaging;

import com.nhyh.joojoo.domain.ranking.dto.RankingBroadcastResponse;
import com.nhyh.joojoo.domain.ranking.service.RankingSnapshotService;
import com.nhyh.joojoo.domain.ranking.service.RankingSnapshotService.RankingBoardRow;
import com.nhyh.joojoo.global.game.GameClock;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * 현재가 기준 수익률 랭킹 보드를 공유 토픽 {@code /topic/rankings/return-rate} 로 브로드캐스트한다.
 *
 * <p>계산은 {@link RankingSnapshotService#computeReturnRateBoard()}(부수효과 없는 인메모리 재계산)를 재사용하고,
 * 여기서는 화면 표시용 반올림·페이로드 조립·발행만 담당한다. 수익률 순위 오름차순 전체 보드를 한 번에 내려주며,
 * 아직 실거래 유저가 하나도 없으면(보낼 데이터 없음) 발행하지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RankingRealtimeBroadcaster {

    static final String TOPIC = "/topic/rankings/return-rate";

    private final RankingSnapshotService rankingSnapshotService;
    private final SimpMessagingTemplate messagingTemplate;
    private final GameClock gameClock;

    /** 현재가 기준 전체 수익률 랭킹 보드를 계산해 공유 토픽으로 발행한다. */
    public void broadcast() {
        List<RankingBoardRow> board = rankingSnapshotService.computeReturnRateBoard();
        if (board.isEmpty()) {
            return;   // 실거래 유저가 아직 없어 보낼 랭킹이 없다.
        }

        List<RankingBroadcastResponse.Item> items = board.stream()
                .map(row -> new RankingBroadcastResponse.Item(
                        row.characterId(),
                        row.nickname(),
                        row.profit(),
                        toDisplayRate(row.returnRate()),
                        row.profitRank(),
                        row.returnRateRank()))
                .toList();

        messagingTemplate.convertAndSend(TOPIC,
                new RankingBroadcastResponse(gameClock.now().toOffsetDateTime(), items));

        if (log.isDebugEnabled()) {
            log.debug("Ranking realtime pushed: count={}", items.size());
        }
    }

    /** 저장·계산은 수익률 소수 4자리, 화면 표시는 2자리로 반올림한다(REST 조회와 동일). */
    private BigDecimal toDisplayRate(BigDecimal returnRate) {
        return returnRate.setScale(2, RoundingMode.HALF_UP);
    }
}
