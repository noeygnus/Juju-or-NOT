package com.nhyh.joojoo.domain.chat.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.nhyh.joojoo.domain.chat.service.ChatMarketContextProvider.MarketContext;
import com.nhyh.joojoo.domain.news.entity.NewsBrief;
import com.nhyh.joojoo.domain.news.repository.NewsBriefRepository;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.game.ReplayCursor;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChatMarketContextProviderTest {

    // rawBar=40, barCount=184 → gameDayNo = 40 % 184 + 1 = 41
    private static final long RAW_BAR = 40L;
    private static final int BAR_COUNT = 184;
    private static final int GAME_DAY_NO = 41;

    @Mock
    ReplayCursor replayCursor;
    @Mock
    GameClock gameClock;
    @Mock
    NewsBriefRepository newsBriefRepository;

    @InjectMocks
    ChatMarketContextProvider provider;

    @Test
    @DisplayName("현재 거래일 브리핑이 있으면 그 날짜와 개장 상태(OPEN)를 반환한다")
    void resolve_currentBriefPresent_returnsDateAndOpen() {
        given(newsBriefRepository.findMaxGameDayNo()).willReturn(BAR_COUNT);
        given(replayCursor.rawBarIndex()).willReturn(RAW_BAR);
        NewsBrief brief = mock(NewsBrief.class);
        given(brief.getGameDate()).willReturn(LocalDate.of(2022, 6, 10));
        given(newsBriefRepository.findByGameDayNo(GAME_DAY_NO)).willReturn(Optional.of(brief));
        given(gameClock.isOpen()).willReturn(true);

        MarketContext context = provider.resolve();

        assertThat(context.gameDate()).isEqualTo(LocalDate.of(2022, 6, 10));
        assertThat(context.marketStatus()).isEqualTo("TRADING");
    }

    @Test
    @DisplayName("현재 거래일 브리핑이 누락되면 직전 거래일 날짜로 대체하고 폐장 상태(CLOSED)를 반환한다")
    void resolve_currentBriefMissing_fallsBackToPreviousAndClosed() {
        given(newsBriefRepository.findMaxGameDayNo()).willReturn(BAR_COUNT);
        given(replayCursor.rawBarIndex()).willReturn(RAW_BAR);
        given(newsBriefRepository.findByGameDayNo(GAME_DAY_NO)).willReturn(Optional.empty());
        NewsBrief previous = mock(NewsBrief.class);
        given(previous.getGameDate()).willReturn(LocalDate.of(2022, 6, 9));
        given(newsBriefRepository.findTopByGameDayNoLessThanEqualOrderByGameDayNoDesc(GAME_DAY_NO))
                .willReturn(Optional.of(previous));
        given(gameClock.isOpen()).willReturn(false);

        MarketContext context = provider.resolve();

        assertThat(context.gameDate()).isEqualTo(LocalDate.of(2022, 6, 9));
        assertThat(context.marketStatus()).isEqualTo("CLOSED");
    }

    @Test
    @DisplayName("적재된 브리핑이 없으면 gameDate 는 null 이다")
    void resolve_noBriefs_returnsNullDate() {
        given(newsBriefRepository.findMaxGameDayNo()).willReturn(null);
        given(gameClock.isOpen()).willReturn(true);

        MarketContext context = provider.resolve();

        assertThat(context.gameDate()).isNull();
        assertThat(context.marketStatus()).isEqualTo("TRADING");
    }
}
