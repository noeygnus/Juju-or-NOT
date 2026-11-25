package com.nhyh.joojoo.domain.news.service;

import com.nhyh.joojoo.domain.news.dto.NewsIssueDetailResponse;
import com.nhyh.joojoo.domain.news.dto.NewsIssueDetailResponse.ArticleItem;
import com.nhyh.joojoo.domain.news.dto.NewsIssueDetailResponse.SectionItem;
import com.nhyh.joojoo.domain.news.dto.NewsIssueListResponse;
import com.nhyh.joojoo.domain.news.dto.NewsIssueListResponse.IssueItem;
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
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 화면 그리드의 세션 번호(1~36)와 현재 리플레이 커서(rawBar)를 조합해 실제 거래일(gameDayNo)을 역산하고,
 * 그 거래일에 생성된 이슈를 issue_rank 오름차순으로 반환한다.
 * sessionNo 생략 시 현재 라이브 세션을 대상으로 한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NewsIssueQueryService {

    private final ReplayCursor replayCursor;
    private final NewsBriefRepository newsBriefRepository;
    private final NewsIssueRepository newsIssueRepository;
    private final ActiveUserGuard activeUserGuard;

    public NewsIssueListResponse getIssues(Long userId, Integer sessionNo) {
        activeUserGuard.requireActive(userId);

        long rawBar = replayCursor.rawBarIndex();
        int currentSessionNo = (int) (rawBar % ReplayCursor.BARS_PER_DAY) + 1;
        int targetSessionNo = resolveSessionNo(sessionNo, currentSessionNo);

        Integer barCount = newsBriefRepository.findMaxGameDayNo();
        if (barCount == null || barCount <= 0) {
            // 적재된 브리핑이 전혀 없으면 역산 기준이 없으므로 빈 응답으로 처리한다.
            return new NewsIssueListResponse(targetSessionNo, currentSessionNo, 0, null, List.of());
        }

        long blockStart = rawBar - (rawBar % ReplayCursor.BARS_PER_DAY);
        long targetRawBar = blockStart + (targetSessionNo - 1);
        int gameDayNo = (int) (targetRawBar % barCount) + 1;

        return newsBriefRepository.findByGameDayNo(gameDayNo)
                .map(brief -> toResponse(targetSessionNo, currentSessionNo, gameDayNo, brief))
                // 누락일(예: 39, 83)이면 브리핑이 없으므로 200 + gameDate=null, issues=[] 로 응답한다.
                .orElseGet(() -> new NewsIssueListResponse(
                        targetSessionNo, currentSessionNo, gameDayNo, null, List.of()));
    }

    /** sessionNo 를 결정·검증한다. 생략 시 현재 세션, 범위 밖이면 INVALID_SESSION_NO, 미래 장이면 FUTURE_SESSION_NOT_ALLOWED. */
    private int resolveSessionNo(Integer sessionNo, int currentSessionNo) {
        if (sessionNo == null) {
            return currentSessionNo;
        }
        if (sessionNo < 1 || sessionNo > ReplayCursor.BARS_PER_DAY) {
            throw new CustomException(ErrorCode.INVALID_SESSION_NO);
        }
        if (sessionNo > currentSessionNo) {
            throw new CustomException(ErrorCode.FUTURE_SESSION_NOT_ALLOWED);
        }
        return sessionNo;
    }

    private NewsIssueListResponse toResponse(int sessionNo, int currentSessionNo, int gameDayNo, NewsBrief brief) {
        List<IssueItem> issues = newsIssueRepository.findByNewsBriefIdOrderByIssueRankAsc(brief.getId()).stream()
                .map(issue -> new IssueItem(
                        issue.getIssueCode(),
                        issue.getIssueRank(),
                        issue.getTitle(),
                        issue.getImageUrl(),
                        issue.getKeywords()))
                .toList();
        return new NewsIssueListResponse(sessionNo, currentSessionNo, gameDayNo, brief.getGameDate(), issues);
    }

    /**
     * issueId(= issue_code)로 이슈 1건의 상세를 조회한다.
     * gameDayNo/gameDate 는 이슈가 속한 브리핑에서 가져오고, sections/articles 는 노출 순서로 정렬해 반환한다.
     */
    public NewsIssueDetailResponse getIssueDetail(Long userId, String issueId) {
        activeUserGuard.requireActive(userId);

        NewsIssue issue = newsIssueRepository.findByIssueCode(issueId)
                .orElseThrow(() -> new CustomException(ErrorCode.ISSUE_NOT_FOUND));

        // 이슈의 newsBriefId 는 FK(non-null)이므로 정상 데이터면 항상 존재한다(무결성 방어로 동일 404 처리).
        NewsBrief brief = newsBriefRepository.findById(issue.getNewsBriefId())
                .orElseThrow(() -> new CustomException(ErrorCode.ISSUE_NOT_FOUND));

        List<SectionItem> sections = issue.getSections().stream()
                .sorted(Comparator.comparingInt(NewsSection::sectionOrder))
                .map(section -> new SectionItem(section.sectionOrder(), section.title(), section.content()))
                .toList();

        List<ArticleItem> articles = issue.getArticles().stream()
                .sorted(Comparator.comparingInt(NewsArticle::articleRank))
                .map(article -> new ArticleItem(article.articleRank(), article.displayTitle(),
                        article.publisher(), article.publishedDate(), article.originalUrl()))
                .toList();

        return new NewsIssueDetailResponse(
                issue.getIssueCode(),
                brief.getGameDayNo(),
                brief.getGameDate(),
                issue.getIssueRank(),
                issue.getCategory(),
                issue.getTitle(),
                issue.getImageUrl(),
                issue.getSummaryPoints(),
                sections,
                issue.getKeywords(),
                articles);
    }
}
