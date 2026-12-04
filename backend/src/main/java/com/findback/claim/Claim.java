package com.findback.claim;

import com.findback.common.ApiException;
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
import jakarta.persistence.Version;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * An ownership claim on a FOUND report.
 *
 * <pre>
 * PENDING ──approve──▶ APPROVED ──both parties confirm──▶ (completed; item RETURNED)
 *    │                    │
 *    ├──reject──▶ REJECTED ◀──revoke (moderator)
 *    └──withdraw─▶ WITHDRAWN ◀──withdraw (before completion)
 * </pre>
 */
@Entity
@Table(name = "claims")
public class Claim {

    public enum Party {
        FINDER,
        CLAIMANT
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false, updatable = false)
    private Report report;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "claimant_id", nullable = false, updatable = false)
    private User claimant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lost_report_id")
    private Report lostReport;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ClaimStatus status = ClaimStatus.PENDING;

    @Column(name = "verification_answer", nullable = false, length = 500)
    private String verificationAnswer;

    @Column(name = "supporting_details", length = 1000)
    private String supportingDetails;

    @Column(name = "decision_note", length = 300)
    private String decisionNote;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "finder_confirmed_at")
    private Instant finderConfirmedAt;

    @Column(name = "claimant_confirmed_at")
    private Instant claimantConfirmedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Version
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Claim() {
        // for JPA
    }

    public Claim(Report report, User claimant, Report lostReport, String verificationAnswer,
            String supportingDetails) {
        this.report = report;
        this.claimant = claimant;
        this.lostReport = lostReport;
        this.verificationAnswer = verificationAnswer;
        this.supportingDetails = supportingDetails;
    }

    public void approve(String note, Instant at) {
        require(status == ClaimStatus.PENDING, "Only pending claims can be approved");
        status = ClaimStatus.APPROVED;
        decisionNote = note;
        decidedAt = at;
    }

    public void reject(String note, Instant at) {
        require(status == ClaimStatus.PENDING, "Only pending claims can be rejected");
        status = ClaimStatus.REJECTED;
        decisionNote = note;
        decidedAt = at;
    }

    /** The claimant changes their mind, before the handover has been completed. */
    public void withdraw(Instant at) {
        require(status == ClaimStatus.PENDING || (status == ClaimStatus.APPROVED && completedAt == null),
                "This claim can no longer be withdrawn");
        status = ClaimStatus.WITHDRAWN;
        decidedAt = at;
    }

    /** A moderator overturns an approval (dispute resolution), before the handover has been completed. */
    public void revoke(String reason, Instant at) {
        require(status == ClaimStatus.APPROVED && completedAt == null, "Only approved, uncompleted claims can be revoked");
        status = ClaimStatus.REJECTED;
        decisionNote = reason;
        decidedAt = at;
        finderConfirmedAt = null;
        claimantConfirmedAt = null;
    }

    /**
     * Records one party's confirmation that the item changed hands. Idempotent per party.
     *
     * @return true when this confirmation completed the handover
     */
    public boolean confirmHandover(Party party, Instant at) {
        require(status == ClaimStatus.APPROVED, "Only approved claims can be handed over");
        require(completedAt == null, "The handover is already complete");
        if (party == Party.FINDER && finderConfirmedAt == null) {
            finderConfirmedAt = at;
        } else if (party == Party.CLAIMANT && claimantConfirmedAt == null) {
            claimantConfirmedAt = at;
        }
        if (finderConfirmedAt != null && claimantConfirmedAt != null) {
            completedAt = at;
            return true;
        }
        return false;
    }

    public boolean isOpen() {
        return status == ClaimStatus.PENDING || (status == ClaimStatus.APPROVED && completedAt == null);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw ApiException.conflict("INVALID_CLAIM_STATUS", message);
        }
    }

    public Long getId() {
        return id;
    }

    public Report getReport() {
        return report;
    }

    public User getClaimant() {
        return claimant;
    }

    public Report getLostReport() {
        return lostReport;
    }

    public ClaimStatus getStatus() {
        return status;
    }

    public String getVerificationAnswer() {
        return verificationAnswer;
    }

    public String getSupportingDetails() {
        return supportingDetails;
    }

    public String getDecisionNote() {
        return decisionNote;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public Instant getFinderConfirmedAt() {
        return finderConfirmedAt;
    }

    public Instant getClaimantConfirmedAt() {
        return claimantConfirmedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
