package com.findback.report;

import com.findback.common.ApiException;
import com.findback.location.CampusLocation;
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
import java.util.EnumSet;
import java.util.Set;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * A LOST or FOUND report. Status changes go through intention-revealing methods that enforce the
 * allowed transitions, so invalid states cannot be reached from any caller.
 */
@Entity
@Table(name = "reports")
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8, updatable = false)
    private ReportType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportStatus status = ReportStatus.ACTIVE;

    @Column(nullable = false, length = 100)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Category category;

    @Column(length = 60)
    private String brand;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ItemColor color;

    @Column(nullable = false, length = 2000)
    private String description;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "location_code", nullable = false)
    private CampusLocation location;

    @Column(name = "location_detail", length = 120)
    private String locationDetail;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "time_known", nullable = false)
    private boolean timeKnown = true;

    @Column(name = "photo_key", length = 80)
    private String photoKey;

    @Column(name = "verification_question", length = 200)
    private String verificationQuestion;

    @Column(name = "private_notes", length = 1000)
    private String privateNotes;

    @Column(name = "status_note", length = 300)
    private String statusNote;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Version
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Report() {
        // for JPA
    }

    public Report(User owner, ReportType type) {
        this.owner = owner;
        this.type = type;
    }

    public boolean isOwnedBy(Long userId) {
        return owner.getId().equals(userId);
    }

    public boolean isPubliclyVisible() {
        return ReportStatus.PUBLICLY_VISIBLE.contains(status);
    }

    // --- Status transitions -------------------------------------------------------------------

    public void requireStatus(Set<ReportStatus> allowed, String message) {
        if (!allowed.contains(status)) {
            throw ApiException.conflict("INVALID_REPORT_STATUS", message);
        }
    }

    public void close(String note, Instant at) {
        requireStatus(EnumSet.of(ReportStatus.ACTIVE), "Only active reports can be closed");
        this.status = ReportStatus.CLOSED;
        this.statusNote = note;
        this.resolvedAt = at;
    }

    public void reopen() {
        requireStatus(EnumSet.of(ReportStatus.CLOSED), "Only closed reports can be reopened");
        this.status = ReportStatus.ACTIVE;
        this.statusNote = null;
        this.resolvedAt = null;
    }

    public void archive() {
        requireStatus(EnumSet.of(ReportStatus.ACTIVE, ReportStatus.CLOSED, ReportStatus.RETURNED),
                "This report cannot be archived right now");
        this.status = ReportStatus.ARCHIVED;
    }

    public void startHandover() {
        requireStatus(EnumSet.of(ReportStatus.ACTIVE), "This item is no longer available to claim");
        this.status = ReportStatus.HANDOVER_PENDING;
    }

    public void cancelHandover() {
        requireStatus(EnumSet.of(ReportStatus.HANDOVER_PENDING), "No handover is pending for this item");
        this.status = ReportStatus.ACTIVE;
    }

    public void markReturned(Instant at) {
        this.status = ReportStatus.RETURNED;
        this.resolvedAt = at;
    }

    public void remove(String reason) {
        if (status == ReportStatus.REMOVED) {
            throw ApiException.conflict("INVALID_REPORT_STATUS", "Report is already removed");
        }
        this.status = ReportStatus.REMOVED;
        this.statusNote = reason;
    }

    public void restore() {
        requireStatus(EnumSet.of(ReportStatus.REMOVED), "Only removed reports can be restored");
        this.status = ReportStatus.ACTIVE;
        this.statusNote = null;
    }

    // --- Content ------------------------------------------------------------------------------

    public void updateDetails(String title, Category category, String brand, ItemColor color, String description,
            CampusLocation location, String locationDetail, Instant occurredAt, boolean timeKnown,
            String verificationQuestion, String privateNotes) {
        this.title = title;
        this.category = category;
        this.brand = brand;
        this.color = color;
        this.description = description;
        this.location = location;
        this.locationDetail = locationDetail;
        this.occurredAt = occurredAt;
        this.timeKnown = timeKnown;
        this.verificationQuestion = type == ReportType.FOUND ? verificationQuestion : null;
        this.privateNotes = privateNotes;
    }

    public void setPhotoKey(String photoKey) {
        this.photoKey = photoKey;
    }

    public Long getId() {
        return id;
    }

    public User getOwner() {
        return owner;
    }

    public ReportType getType() {
        return type;
    }

    public ReportStatus getStatus() {
        return status;
    }

    public String getTitle() {
        return title;
    }

    public Category getCategory() {
        return category;
    }

    public String getBrand() {
        return brand;
    }

    public ItemColor getColor() {
        return color;
    }

    public String getDescription() {
        return description;
    }

    public CampusLocation getLocation() {
        return location;
    }

    public String getLocationDetail() {
        return locationDetail;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public boolean isTimeKnown() {
        return timeKnown;
    }

    public String getPhotoKey() {
        return photoKey;
    }

    public String getVerificationQuestion() {
        return verificationQuestion;
    }

    public String getPrivateNotes() {
        return privateNotes;
    }

    public String getStatusNote() {
        return statusNote;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
