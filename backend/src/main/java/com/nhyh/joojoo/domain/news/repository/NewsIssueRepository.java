package com.nhyh.joojoo.domain.news.repository;

import com.nhyh.joojoo.domain.news.entity.NewsIssue;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NewsIssueRepository extends JpaRepository<NewsIssue, Long> {

    /** 브리핑의 상위 이슈(issue_rank <= maxRank)를 순위 오름차순으로 조회한다. 존재하는 순위만 반환된다. */
    List<NewsIssue> findByNewsBriefIdAndIssueRankLessThanEqualOrderByIssueRankAsc(Long newsBriefId, int maxRank);

    /** 브리핑의 전체 이슈를 순위 오름차순으로 조회한다. */
    List<NewsIssue> findByNewsBriefIdOrderByIssueRankAsc(Long newsBriefId);

    /** 이슈 코드(UNIQUE)로 이슈 1건을 조회한다. */
    Optional<NewsIssue> findByIssueCode(String issueCode);
}
