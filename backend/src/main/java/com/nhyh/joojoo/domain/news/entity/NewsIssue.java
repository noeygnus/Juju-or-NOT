package com.nhyh.joojoo.domain.news.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.List;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 마켓 브리핑에 속한 이슈. news_briefs 를 원시 FK(news_brief_id)로 참조한다(양방향 미사용).
 * 하위 구조(summary_points/keywords/sections/articles)는 원본 구조 그대로 JSONB 컬럼에 담는다.
 */
@Entity
@Table(name = "news_issues")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NewsIssue extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "news_issue_id")
    private Long id;

    @Column(name = "news_brief_id", nullable = false)
    private Long newsBriefId;

    @Column(name = "issue_rank", nullable = false)
    private Integer issueRank;

    @Column(name = "issue_code", nullable = false, unique = true, length = 30)
    private String issueCode;

    @Column(name = "category", nullable = false, length = 20)
    private String category;

    @Column(name = "title", nullable = false, columnDefinition = "TEXT")
    private String title;

    @Column(name = "image_type", nullable = false, length = 20)
    private String imageType;

    @Column(name = "image_url", nullable = false, columnDefinition = "TEXT")
    private String imageUrl;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "summary_points", nullable = false, columnDefinition = "jsonb")
    private List<String> summaryPoints;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "keywords", nullable = false, columnDefinition = "jsonb")
    private List<String> keywords;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "sections", nullable = false, columnDefinition = "jsonb")
    private List<NewsSection> sections;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "articles", nullable = false, columnDefinition = "jsonb")
    private List<NewsArticle> articles;

    @Builder
    private NewsIssue(Long newsBriefId, Integer issueRank, String issueCode, String category,
                      String title, String imageType, String imageUrl,
                      List<String> summaryPoints, List<String> keywords,
                      List<NewsSection> sections, List<NewsArticle> articles) {
        this.newsBriefId = newsBriefId;
        this.issueRank = issueRank;
        this.issueCode = issueCode;
        this.category = category;
        this.title = title;
        this.imageType = imageType;
        this.imageUrl = imageUrl;
        this.summaryPoints = summaryPoints;
        this.keywords = keywords;
        this.sections = sections;
        this.articles = articles;
    }
}
