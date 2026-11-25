package com.nhyh.joojoo.domain.news.service;

import com.nhyh.joojoo.domain.news.dto.MarketBriefingEvent;
import com.nhyh.joojoo.domain.news.dto.MarketBriefingEvent.IssuePayload;
import com.nhyh.joojoo.domain.news.entity.NewsBrief;
import com.nhyh.joojoo.domain.news.repository.NewsBriefRepository;
import com.nhyh.joojoo.domain.news.repository.NewsIssueRepository;
import com.nhyh.joojoo.global.game.GameClock;
import com.nhyh.joojoo.global.game.ReplayCursor;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "오늘의 시장 브리핑"을 결정한다. 리플레이 커서(주식과 동일)로 현재 장을 계산해
 * 해당 game_day_no 의 브리핑을 조회하며, 폐장·누락일은 이벤트 타입으로 표현한다.
 *
 * <p>현재 장 매핑: {@code gameDayNo = (rawBar % barCount) + 1}, {@code sessionNo = (rawBar % BARS_PER_DAY) + 1}.
 * barCount(=loop 길이)는 적재된 브리핑의 최대 game_day_no 이며, 주식 엔진 barCount 와 일치해야 시점이 어긋나지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NewsBriefingService {

    private static final int MAX_ISSUE_RANK = 3;

    private final NewsBriefRepository newsBriefRepository;
    private final NewsIssueRepository newsIssueRepository;
    private final ReplayCursor replayCursor;
    private final GameClock gameClock;

    // 적재된 브리핑의 최대 game_day_no(=barCount) 캐시. 데이터가 없으면(null) 다음 호출에서 다시 조회한다.
    private volatile Integer cachedBarCount;

    /** 현재 시각 기준 시장 브리핑 이벤트. 폐장이면 CLOSED, 현재 장 브리핑이 없으면 NOT_FOUND. */
    public MarketBriefingEvent currentEvent() {
        if (!gameClock.isOpen()) {
            return MarketBriefingEvent.closed();
        }
        int barCount = barCount();
        if (barCount <= 0) {
            return MarketBriefingEvent.closed();   // 적재된 브리핑이 없음: 방송할 대상이 없음
        }

        long rawBar = replayCursor.rawBarIndex();
        int gameDayNo = (int) (rawBar % barCount) + 1;
        int sessionNo = (int) (rawBar % ReplayCursor.BARS_PER_DAY) + 1;

        return newsBriefRepository.findByGameDayNo(gameDayNo)
                .map(brief -> toBriefing(brief, gameDayNo, sessionNo))
                .orElseGet(() -> MarketBriefingEvent.notFound(gameDayNo, sessionNo));
    }

    private MarketBriefingEvent toBriefing(NewsBrief brief, int gameDayNo, int sessionNo) {
        List<IssuePayload> issues = newsIssueRepository
                .findByNewsBriefIdAndIssueRankLessThanEqualOrderByIssueRankAsc(brief.getId(), MAX_ISSUE_RANK)
                .stream()
                .map(issue -> new IssuePayload(issue.getIssueRank(), issue.getTitle(), issue.getKeywords()))
                .toList();
        return MarketBriefingEvent.briefing(gameDayNo, sessionNo,
                brief.getGameDate(), brief.getOneLineSummary(), issues);
    }

    private int barCount() {
        Integer count = cachedBarCount;
        if (count == null) {
            count = newsBriefRepository.findMaxGameDayNo();
            cachedBarCount = count;
        }
        return count == null ? 0 : count;
    }
}
