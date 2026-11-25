package com.nhyh.joojoo.domain.chat.service;

import com.nhyh.joojoo.domain.news.entity.NewsBrief;
import com.nhyh.joojoo.domain.news.repository.NewsBriefRepository;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.game.ReplayCursor;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * AI 서버에 전달할 게임 시점(game_date)과 시장 상태(market_status)를 산출한다.
 * game_date 는 뉴스 도메인과 동일하게 현재 리플레이 커서 → gameDayNo → 브리핑 날짜로 역산한다.
 */
@Component
@RequiredArgsConstructor
public class ChatMarketContextProvider {

    private static final String STATUS_OPEN = "TRADING";
    private static final String STATUS_CLOSED = "CLOSED";

    private final ReplayCursor replayCursor;
    private final GameClock gameClock;
    private final NewsBriefRepository newsBriefRepository;

    public MarketContext resolve() {
        return new MarketContext(resolveGameDate(), gameClock.isOpen() ? STATUS_OPEN : STATUS_CLOSED);
    }

    private LocalDate resolveGameDate() {
        Integer barCount = newsBriefRepository.findMaxGameDayNo();
        if (barCount == null || barCount <= 0) {
            return null;
        }
        long rawBar = replayCursor.rawBarIndex();
        int gameDayNo = (int) (rawBar % barCount) + 1;
        return newsBriefRepository.findByGameDayNo(gameDayNo)
                .map(NewsBrief::getGameDate)
                // 현재 거래일 브리핑이 누락된 날이면 직전 거래일의 날짜로 대체한다.
                .orElseGet(() -> newsBriefRepository
                        .findTopByGameDayNoLessThanEqualOrderByGameDayNoDesc(gameDayNo)
                        .map(NewsBrief::getGameDate)
                        .orElse(null));
    }

    /** AI 요청에 실을 게임 시점 컨텍스트. */
    public record MarketContext(LocalDate gameDate, String marketStatus) {

        /** 장중 여부. AI 로 보낼 질문을 가공할지 판단하는 데 쓴다. */
        public boolean isTrading() {
            return STATUS_OPEN.equals(marketStatus);
        }
    }
}
