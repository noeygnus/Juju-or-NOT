package com.nhyh.joojoo.domain.news.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import com.nhyh.joojoo.domain.news.dto.NewsIssueDetailResponse;
import com.nhyh.joojoo.domain.news.dto.NewsIssueListResponse;
import com.nhyh.joojoo.domain.news.entity.NewsArticle;
import com.nhyh.joojoo.domain.news.entity.NewsBrief;
import com.nhyh.joojoo.domain.news.entity.NewsIssue;
import com.nhyh.joojoo.domain.news.entity.NewsSection;
import com.nhyh.joojoo.domain.news.repository.NewsBriefRepository;
import com.nhyh.joojoo.domain.news.repository.NewsIssueRepository;
import com.nhyh.joojoo.domain.user.service.ActiveUserGuard;
import com.nhyh.joojoo.global.exception.CustomException;
import com.nhyh.joojoo.global.exception.ErrorCode;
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

@ExtendWith(MockitoExtension.class)
class NewsIssueQueryServiceTest {

    private static final long USER_ID = 7L;
    // rawBar=40 → currentSessionNo = 40 % 36 + 1 = 5, blockStart = 36.
    private static final long RAW_BAR = 40L;
    private static final int BAR_COUNT = 184;

    @Mock
    ReplayCursor replayCursor;
    @Mock
    NewsBriefRepository newsBriefRepository;
    @Mock
    NewsIssueRepository newsIssueRepository;
    @Mock
    ActiveUserGuard activeUserGuard;

    @InjectMocks
    NewsIssueQueryService newsIssueQueryService;

    @Test
    @DisplayName("sessionNo 생략 시 현재 세션의 gameDayNo 이슈를 issueRank 오름차순으로 반환한다")
    void getIssues_currentSession_returnsOrderedIssues() {
        // rawBar=40 → currentSessionNo=5, targetRawBar=36+4=40, gameDayNo = 40 % 184 + 1 = 41
        given(replayCursor.rawBarIndex()).willReturn(RAW_BAR);
        given(newsBriefRepository.findMaxGameDayNo()).willReturn(BAR_COUNT);
        NewsBrief brief = briefWith(100L, LocalDate.of(2022, 3, 19));
        given(newsBriefRepository.findByGameDayNo(41)).willReturn(Optional.of(brief));
        given(newsIssueRepository.findByNewsBriefIdOrderByIssueRankAsc(100L)).willReturn(List.of(
                issue("2022-03-19_1", 1, "이슈1", "/images/news/a.png", List.of("물가", "둔화")),
                issue("2022-03-19_2", 2, "이슈2", "/images/news/b.png", List.of("정부"))));

        NewsIssueListResponse result = newsIssueQueryService.getIssues(USER_ID, null);

        assertThat(result.sessionNo()).isEqualTo(5);
        assertThat(result.currentSessionNo()).isEqualTo(5);
        assertThat(result.gameDayNo()).isEqualTo(41);
        assertThat(result.gameDate()).isEqualTo(LocalDate.of(2022, 3, 19));
        assertThat(result.issues()).extracting(NewsIssueListResponse.IssueItem::issueRank)
                .containsExactly(1, 2);
        NewsIssueListResponse.IssueItem first = result.issues().get(0);
        assertThat(first.issueId()).isEqualTo("2022-03-19_1");
        assertThat(first.title()).isEqualTo("이슈1");
        assertThat(first.imageUrl()).isEqualTo("/images/news/a.png");
        assertThat(first.keywords()).containsExactly("물가", "둔화");
    }

    @Test
    @DisplayName("특정 sessionNo(과거 장)를 지정하면 해당 gameDayNo로 역산해 이슈를 반환한다")
    void getIssues_pastSession_reverseCalculatesGameDayNo() {
        // rawBar=40 → currentSessionNo=5, sessionNo=2 → targetRawBar=36+1=37, gameDayNo = 37 % 184 + 1 = 38
        given(replayCursor.rawBarIndex()).willReturn(RAW_BAR);
        given(newsBriefRepository.findMaxGameDayNo()).willReturn(BAR_COUNT);
        NewsBrief brief = briefWith(200L, LocalDate.of(2022, 3, 16));
        given(newsBriefRepository.findByGameDayNo(38)).willReturn(Optional.of(brief));
        given(newsIssueRepository.findByNewsBriefIdOrderByIssueRankAsc(200L)).willReturn(List.of(
                issue("2022-03-16_1", 1, "과거이슈", "/images/news/c.png", List.of("조선"))));

        NewsIssueListResponse result = newsIssueQueryService.getIssues(USER_ID, 2);

        assertThat(result.sessionNo()).isEqualTo(2);
        assertThat(result.currentSessionNo()).isEqualTo(5);
        assertThat(result.gameDayNo()).isEqualTo(38);
        assertThat(result.issues()).hasSize(1);
        assertThat(result.issues().get(0).issueId()).isEqualTo("2022-03-16_1");
    }

    @Test
    @DisplayName("sessionNo가 1~36 범위를 벗어나면 INVALID_SESSION_NO를 던진다")
    void getIssues_sessionNoOutOfRange_throwsInvalidSessionNo() {
        given(replayCursor.rawBarIndex()).willReturn(RAW_BAR);

        assertThatThrownBy(() -> newsIssueQueryService.getIssues(USER_ID, 37))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_SESSION_NO);

        then(newsBriefRepository).should(never()).findMaxGameDayNo();
    }

    @Test
    @DisplayName("sessionNo가 currentSessionNo보다 크면 FUTURE_SESSION_NOT_ALLOWED를 던진다")
    void getIssues_futureSession_throwsFutureSessionNotAllowed() {
        // rawBar=40 → currentSessionNo=5, sessionNo=6(미래)
        given(replayCursor.rawBarIndex()).willReturn(RAW_BAR);

        assertThatThrownBy(() -> newsIssueQueryService.getIssues(USER_ID, 6))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FUTURE_SESSION_NOT_ALLOWED);

        then(newsBriefRepository).should(never()).findMaxGameDayNo();
    }

    @Test
    @DisplayName("역산된 gameDayNo에 브리핑이 없으면 gameDate=null, issues 빈 배열로 응답한다")
    void getIssues_briefMissing_returnsEmptyWithNullDate() {
        given(replayCursor.rawBarIndex()).willReturn(RAW_BAR);
        given(newsBriefRepository.findMaxGameDayNo()).willReturn(BAR_COUNT);
        given(newsBriefRepository.findByGameDayNo(41)).willReturn(Optional.empty());

        NewsIssueListResponse result = newsIssueQueryService.getIssues(USER_ID, null);

        assertThat(result.sessionNo()).isEqualTo(5);
        assertThat(result.currentSessionNo()).isEqualTo(5);
        assertThat(result.gameDayNo()).isEqualTo(41);
        assertThat(result.gameDate()).isNull();
        assertThat(result.issues()).isEmpty();
        then(newsIssueRepository).should(never()).findByNewsBriefIdOrderByIssueRankAsc(org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    @DisplayName("비활성 사용자면 USER_NOT_ACTIVE를 던진다")
    void getIssues_inactiveUser_throwsUserNotActive() {
        given(activeUserGuard.requireActive(USER_ID))
                .willThrow(new CustomException(ErrorCode.USER_NOT_ACTIVE));

        assertThatThrownBy(() -> newsIssueQueryService.getIssues(USER_ID, null))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_ACTIVE);

        then(replayCursor).should(never()).rawBarIndex();
    }

    @Test
    @DisplayName("issueCode로 이슈 상세를 브리핑 정보와 함께 반환한다(sections는 sectionOrder, articles는 articleRank 오름차순 정렬)")
    void getIssueDetail_returnsDetailWithBriefAndSortedChildren() {
        NewsIssue issue = NewsIssue.builder()
                .newsBriefId(50L)
                .issueRank(1)
                .issueCode("2022-03-19_1")
                .category("MARKET")
                .title("연준 매파 발언")
                .imageUrl("/images/news/market_default.png")
                .summaryPoints(List.of("요약1", "요약2"))
                .keywords(List.of("연준", "FOMC"))
                // 정렬 검증을 위해 역순으로 입력한다.
                .sections(List.of(
                        new NewsSection(2, "섹션2", "본문2"),
                        new NewsSection(1, "섹션1", "본문1")))
                .articles(List.of(
                        new NewsArticle(2, "n2", "언론사B", "2026-09-15", "기사2", "https://ex.com/2", "src2"),
                        new NewsArticle(1, "n1", "언론사A", "2026-09-15", "기사1", "https://ex.com/1", "src1")))
                .build();
        given(newsIssueRepository.findByIssueCode("2022-03-19_1")).willReturn(Optional.of(issue));
        NewsBrief brief = mock(NewsBrief.class);
        given(brief.getGameDayNo()).willReturn(35);
        given(brief.getGameDate()).willReturn(LocalDate.of(2022, 3, 19));
        given(newsBriefRepository.findById(50L)).willReturn(Optional.of(brief));

        NewsIssueDetailResponse result = newsIssueQueryService.getIssueDetail(USER_ID, "2022-03-19_1");

        assertThat(result.issueId()).isEqualTo("2022-03-19_1");
        assertThat(result.gameDayNo()).isEqualTo(35);
        assertThat(result.gameDate()).isEqualTo(LocalDate.of(2022, 3, 19));
        assertThat(result.issueRank()).isEqualTo(1);
        assertThat(result.category()).isEqualTo("MARKET");
        assertThat(result.summaryPoints()).containsExactly("요약1", "요약2");
        assertThat(result.keywords()).containsExactly("연준", "FOMC");
        assertThat(result.sections()).extracting(NewsIssueDetailResponse.SectionItem::sectionOrder)
                .containsExactly(1, 2);
        assertThat(result.articles()).extracting(NewsIssueDetailResponse.ArticleItem::articleRank)
                .containsExactly(1, 2);
        assertThat(result.articles().get(0).displayTitle()).isEqualTo("기사1");
        assertThat(result.articles().get(0).publisher()).isEqualTo("언론사A");
    }

    @Test
    @DisplayName("존재하지 않는 issueId면 ISSUE_NOT_FOUND를 던진다")
    void getIssueDetail_issueNotFound_throwsIssueNotFound() {
        given(newsIssueRepository.findByIssueCode("nope")).willReturn(Optional.empty());

        assertThatThrownBy(() -> newsIssueQueryService.getIssueDetail(USER_ID, "nope"))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ISSUE_NOT_FOUND);
    }

    @Test
    @DisplayName("비활성 사용자면 이슈 상세 조회에서 USER_NOT_ACTIVE를 던진다")
    void getIssueDetail_inactiveUser_throwsUserNotActive() {
        given(activeUserGuard.requireActive(USER_ID))
                .willThrow(new CustomException(ErrorCode.USER_NOT_ACTIVE));

        assertThatThrownBy(() -> newsIssueQueryService.getIssueDetail(USER_ID, "2022-03-19_1"))
                .isInstanceOf(CustomException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_ACTIVE);

        then(newsIssueRepository).should(never()).findByIssueCode(org.mockito.ArgumentMatchers.anyString());
    }

    private NewsBrief briefWith(Long id, LocalDate gameDate) {
        NewsBrief brief = mock(NewsBrief.class);
        given(brief.getId()).willReturn(id);
        given(brief.getGameDate()).willReturn(gameDate);
        return brief;
    }

    private NewsIssue issue(String issueCode, int issueRank, String title, String imageUrl, List<String> keywords) {
        return NewsIssue.builder()
                .newsBriefId(1L)
                .issueRank(issueRank)
                .issueCode(issueCode)
                .title(title)
                .imageUrl(imageUrl)
                .keywords(keywords)
                .build();
    }
}
