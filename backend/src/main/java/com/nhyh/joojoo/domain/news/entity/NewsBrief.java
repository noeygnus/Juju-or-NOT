package com.nhyh.joojoo.domain.news.entity;

import com.nhyh.joojoo.global.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 게임 거래일 1일의 마켓 브리핑. issue_briefing_{game_date}.json 1파일 = 1행.
 * game_day_no("2022-01-03부터 k번째 거래일")를 현재 장 조회의 주 키로 사용한다(비연속 가능).
 */
@Entity
@Table(name = "news_briefs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NewsBrief extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "news_brief_id")
    private Long id;

    @Column(name = "game_day_no", nullable = false, unique = true)
    private Integer gameDayNo;

    @Column(name = "game_date", nullable = false, unique = true)
    private LocalDate gameDate;

    @Column(name = "source_date", nullable = false)
    private LocalDate sourceDate;

    @Column(name = "one_line_summary", nullable = false, columnDefinition = "TEXT")
    private String oneLineSummary;

    @Column(name = "issue_count", nullable = false)
    private Integer issueCount;

    @Column(name = "schema_version", nullable = false, length = 10)
    private String schemaVersion;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Builder
    private NewsBrief(Integer gameDayNo, LocalDate gameDate, LocalDate sourceDate,
                      String oneLineSummary, Integer issueCount, String schemaVersion, String status) {
        this.gameDayNo = gameDayNo;
        this.gameDate = gameDate;
        this.sourceDate = sourceDate;
        this.oneLineSummary = oneLineSummary;
        this.issueCount = issueCount;
        this.schemaVersion = schemaVersion;
        this.status = status;
    }
}
