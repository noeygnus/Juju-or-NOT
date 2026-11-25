package com.nhyh.joojoo.domain.portfolio.scheduler;

import com.nhyh.joojoo.domain.portfolio.messaging.PortfolioRealtimePublisher;
import com.nhyh.joojoo.global.game.EngineLeadership;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.stock.repository.HoldingRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 장중 보유 종목 시세 변동을 반영해 보유자의 자산 현황을 주기적으로 {@code /user/queue/portfolio}로 push 한다.
 *
 * <p>매 시세 틱마다 팬아웃하면 비용이 크므로, 스케줄러가 일정 주기(기본 1분)로 <b>보유 종목이 있는 활성 사용자</b>만
 * 대상으로 재평가·전송한다. 현금만 있는 사용자는 시세 변동으로 자산이 바뀌지 않으므로 대상이 아니다
 * (체결·게임 보상 시점의 push 는 별도로 동작한다). 최초 진입·새로고침은 REST({@code /api/v1/portfolio/summary})로 조회한다.
 *
 * <p>폐장 중에는 시세가 변하지 않아 발행하지 않는다. 시세를 생성하는 인스턴스에서만 의미가 있으므로
 * 가격 엔진과 동일하게 {@code game.engine.enabled=true} 일 때만 활성화한다(다중 인스턴스 중복 발행 방지).
 * 계산·페이로드는 REST·체결 push 와 동일한 {@link PortfolioRealtimePublisher}(→ getSummary)를 재사용한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "game.engine", name = "enabled", havingValue = "true")
public class PortfolioRealtimeScheduler {

    private final HoldingRepository holdingRepository;
    private final PortfolioRealtimePublisher portfolioRealtimePublisher;
    private final GameClock gameClock;
    private final EngineLeadership engineLeadership;

    /**
     * 주기적으로 보유자 자산을 재평가해 push 한다. 주기는 {@code portfolio.realtime.push-interval-ms}(기본 60,000ms).
     *
     * <p>현재 규모(파일럿)에선 보유자마다 getSummary(지갑·보유·종목별 시세)를 개별 호출한다. 사용자가 많아지면
     * 종목 현재가를 한 번만 조회해 재사용하는 배치 평가(랭킹 스냅샷과 유사)로 개선할 것.
     */
    @Scheduled(fixedDelayString = "${portfolio.realtime.push-interval-ms:60000}")
    public void pushHoldersPortfolio() {
        if (!engineLeadership.isLeader()) {
            return;   // 발행 리더가 아니면 발행하지 않는다(다중 인스턴스 이중 발행 방지).
        }
        if (!gameClock.isOpen()) {
            return;   // 폐장 중에는 시세 변동이 없어 발행하지 않는다.
        }
        try {
            List<Long> holders = holdingRepository.findDistinctActiveUserIdsWithHoldings();
            for (Long userId : holders) {
                // 한 사용자의 발행 실패가 나머지 보유자 push 를 막지 않도록 사용자 단위로 격리한다.
                try {
                    portfolioRealtimePublisher.publish(userId);
                } catch (Exception e) {
                    log.warn("Portfolio realtime push failed (skip user): userId={}", userId, e);
                }
            }
            if (!holders.isEmpty() && log.isDebugEnabled()) {
                log.debug("Portfolio realtime push: holders={}", holders.size());
            }
        } catch (Exception e) {
            // 스케줄러 스레드가 멈추지 않도록 여기서 잡고 다음 주기에 재시도한다.
            log.warn("Portfolio realtime scheduler failed (ignored)", e);
        }
    }
}
