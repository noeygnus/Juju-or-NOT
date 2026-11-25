package com.nhyh.joojoo.domain.news.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.news.dto.MarketBriefingEvent;
import com.nhyh.joojoo.domain.news.dto.MarketBriefingType;
import com.nhyh.joojoo.domain.news.entity.NewsBrief;
import com.nhyh.joojoo.domain.news.entity.NewsIssue;
import com.nhyh.joojoo.domain.news.repository.NewsBriefRepository;
import com.nhyh.joojoo.domain.news.repository.NewsIssueRepository;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.game.ReplayCursor;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class NewsBriefingServiceTest {

    private static final int BAR_COUNT = 184;   // max game_day_no

    @Mock
    NewsBriefRepository newsBriefRepository;
    @Mock
    NewsIssueRepository newsIssueRepository;
    @Mock
    ReplayCursor replayCursor;
    @Mock
    GameClock gameClock;

    @InjectMocks
    NewsBriefingService service;

    private NewsBrief brief(long id, int gameDayNo, LocalDate gameDate, String summary) {
        NewsBrief brief = NewsBrief.builder()
                .gameDayNo(gameDayNo).gameDate(gameDate).sourceDate(gameDate.minusDays(1))
                .oneLineSummary(summary).issueCount(3).schemaVersion("2.0").status("OK")
                .build();
        ReflectionTestUtils.setField(brief, "id", id);
        return brief;
    }

    private NewsIssue issue(int rank, String title, List<String> keywords) {
        return NewsIssue.builder()
                .newsBriefId(5L).issueRank(rank).issueCode("code" + rank).category("MARKET")
                .title(title).imageType("DEFAULT").imageUrl("/img.png")
                .summaryPoints(List.of()).keywords(keywords).sections(List.of()).articles(List.of())
                .build();
    }

    @Test
    @DisplayName("장중이고 현재 장 브리핑이 있으면 이슈를 순위 오름차순으로 담아 반환한다")
    void currentEvent_returnsBriefing() {
        given(gameClock.isOpen()).willReturn(true);
        given(newsBriefRepository.findMaxGameDayNo()).willReturn(BAR_COUNT);
        given(replayCursor.rawBarIndex()).willReturn(4L);   // gameDayNo = 4%184+1 = 5, sessionNo = 4%36+1 = 5
        given(newsBriefRepository.findByGameDayNo(5)).willReturn(
                Optional.of(brief(5L, 5, LocalDate.of(2022, 1, 7), "코스피 상승")));
        given(newsIssueRepository.findByNewsBriefIdAndIssueRankLessThanEqualOrderByIssueRankAsc(5L, 3))
                .willReturn(List.of(
                        issue(1, "반도체 강세", List.of("반도체", "삼성전자", "외국인")),
                        issue(2, "금리 인하 기대", List.of("금리", "연준")),
                        issue(3, "환율 하락", List.of("환율", "달러"))));

        MarketBriefingEvent event = service.currentEvent();

        assertThat(event.type()).isEqualTo(MarketBriefingType.MARKET_BRIEFING);
        assertThat(event.data().gameDayNo()).isEqualTo(5);
        assertThat(event.data().sessionNo()).isEqualTo(5);
        assertThat(event.data().gameDate()).isEqualTo(LocalDate.of(2022, 1, 7));
        assertThat(event.data().oneLineSummary()).isEqualTo("코스피 상승");
        assertThat(event.data().issues()).extracting(MarketBriefingEvent.IssuePayload::issueRank)
                .containsExactly(1, 2, 3);
        // keywords 원본 순서 유지
        assertThat(event.data().issues().get(0).keywords())
                .containsExactly("반도체", "삼성전자", "외국인");
    }

    @Test
    @DisplayName("현재 장 game_day_no 가 누락일이면 BRIEFING_NOT_FOUND 를 반환한다")
    void currentEvent_notFoundOnMissingDay() {
        given(gameClock.isOpen()).willReturn(true);
        given(newsBriefRepository.findMaxGameDayNo()).willReturn(BAR_COUNT);
        given(replayCursor.rawBarIndex()).willReturn(38L);  // gameDayNo = 38%184+1 = 39 (누락일)
        given(newsBriefRepository.findByGameDayNo(39)).willReturn(Optional.empty());

        MarketBriefingEvent event = service.currentEvent();

        assertThat(event.type()).isEqualTo(MarketBriefingType.BRIEFING_NOT_FOUND);
        assertThat(event.data().gameDayNo()).isEqualTo(39);
        assertThat(event.data().sessionNo()).isEqualTo(3);   // 38%36+1
        assertThat(event.data().issues()).isEmpty();
        then(newsIssueRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("폐장 중이면 MARKET_CLOSED 를 반환하고 커서·리포지토리를 조회하지 않는다")
    void currentEvent_closed() {
        given(gameClock.isOpen()).willReturn(false);

        MarketBriefingEvent event = service.currentEvent();

        assertThat(event.type()).isEqualTo(MarketBriefingType.MARKET_CLOSED);
        assertThat(event.data()).isNull();
        then(replayCursor).shouldHaveNoInteractions();
        then(newsBriefRepository).shouldHaveNoInteractions();
        then(newsIssueRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("sessionNo 는 하루 36장 기준으로 순환한다(rawBar 36 → 1번째 장)")
    void currentEvent_sessionNoWrapsPerDay() {
        given(gameClock.isOpen()).willReturn(true);
        given(newsBriefRepository.findMaxGameDayNo()).willReturn(BAR_COUNT);
        given(replayCursor.rawBarIndex()).willReturn(36L);  // gameDayNo = 37, sessionNo = 36%36+1 = 1
        given(newsBriefRepository.findByGameDayNo(37)).willReturn(Optional.empty());

        MarketBriefingEvent event = service.currentEvent();

        assertThat(event.data().gameDayNo()).isEqualTo(37);
        assertThat(event.data().sessionNo()).isEqualTo(1);
    }
}
