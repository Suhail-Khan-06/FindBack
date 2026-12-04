package com.findback.matching;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

/** Records that a (LOST, FOUND) pair has been suggested and its owners notified. */
@Entity
@Table(name = "match_suggestions")
public class MatchSuggestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "lost_report_id", nullable = false)
    private Long lostReportId;

    @Column(name = "found_report_id", nullable = false)
    private Long foundReportId;

    @Column(nullable = false, precision = 5, scale = 4)
    private BigDecimal score;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MatchSuggestion() {
        // for JPA
    }

    public MatchSuggestion(Long lostReportId, Long foundReportId, double score) {
        this.lostReportId = lostReportId;
        this.foundReportId = foundReportId;
        this.score = BigDecimal.valueOf(score).setScale(4, RoundingMode.HALF_UP);
    }

    public Long getLostReportId() {
        return lostReportId;
    }

    public Long getFoundReportId() {
        return foundReportId;
    }

    public BigDecimal getScore() {
        return score;
    }
}
