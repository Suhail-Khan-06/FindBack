package com.findback.moderation;

import com.findback.report.Report;
import com.findback.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "report_flags")
public class ReportFlag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false, updatable = false)
    private Report report;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false, updatable = false)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private FlagReason reason;

    @Column(length = 500)
    private String details;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private FlagStatus status = FlagStatus.OPEN;

    @Column(name = "resolved_by")
    private Long resolvedBy;

    @Column(name = "resolution_note", length = 300)
    private String resolutionNote;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ReportFlag() {
        // for JPA
    }

    public ReportFlag(Report report, User reporter, FlagReason reason, String details) {
        this.report = report;
        this.reporter = reporter;
        this.reason = reason;
        this.details = details;
    }

    public void close(FlagStatus outcome, Long moderatorId, String note, Instant at) {
        this.status = outcome;
        this.resolvedBy = moderatorId;
        this.resolutionNote = note;
        this.resolvedAt = at;
    }

    public Long getId() {
        return id;
    }

    public Report getReport() {
        return report;
    }

    public User getReporter() {
        return reporter;
    }

    public FlagReason getReason() {
        return reason;
    }

    public String getDetails() {
        return details;
    }

    public FlagStatus getStatus() {
        return status;
    }

    public String getResolutionNote() {
        return resolutionNote;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
