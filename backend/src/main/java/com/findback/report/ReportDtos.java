package com.findback.report;

import java.time.Instant;

public final class ReportDtos {

    private ReportDtos() {}

    public record LocationRef(String code, String name, String zone) {}

    /** Card-sized public view used in listings. Contains no private fields. */
    public record ReportSummary(Long id, ReportType type, ReportStatus status, String title, Category category,
            String brand, ItemColor color, LocationRef location, Instant occurredAt, boolean timeKnown,
            String photoUrl, String descriptionPreview, Instant createdAt) {}

    /**
     * Detail view. {@code privateNotes} and {@code statusNote} are filled only for the owner or an
     * administrator; {@code verificationQuestion} only for signed-in viewers of FOUND reports.
     */
    public record ReportDetail(Long id, ReportType type, ReportStatus status, String title, Category category,
            String brand, ItemColor color, String description, LocationRef location, String locationDetail,
            Instant occurredAt, boolean timeKnown, String photoUrl, String reporterName, boolean viewerIsOwner,
            String verificationQuestion, String privateNotes, String statusNote, Instant resolvedAt,
            Instant createdAt, Instant updatedAt) {}

    public static LocationRef location(Report report) {
        return new LocationRef(report.getLocation().getCode(), report.getLocation().getName(),
                report.getLocation().getZone());
    }

    public static String photoUrl(Report report) {
        if (report.getPhotoKey() == null) {
            return null;
        }
        return "/api/reports/" + report.getId() + "/photo?v=" + report.getPhotoKey().substring(0, 8);
    }

    public static ReportSummary summary(Report r) {
        String text = r.getDescription();
        String preview = text.length() <= 160 ? text : text.substring(0, 157).stripTrailing() + "…";
        return new ReportSummary(r.getId(), r.getType(), r.getStatus(), r.getTitle(), r.getCategory(), r.getBrand(),
                r.getColor(), location(r), r.getOccurredAt(), r.isTimeKnown(), photoUrl(r), preview, r.getCreatedAt());
    }

    public static ReportDetail detail(Report r, boolean ownerOrAdmin, boolean viewerIsOwner, boolean signedIn) {
        return new ReportDetail(r.getId(), r.getType(), r.getStatus(), r.getTitle(), r.getCategory(), r.getBrand(),
                r.getColor(), r.getDescription(), location(r), r.getLocationDetail(), r.getOccurredAt(),
                r.isTimeKnown(), photoUrl(r), r.getOwner().publicName(), viewerIsOwner,
                signedIn ? r.getVerificationQuestion() : null,
                ownerOrAdmin ? r.getPrivateNotes() : null,
                ownerOrAdmin ? r.getStatusNote() : null,
                r.getResolvedAt(), r.getCreatedAt(), r.getUpdatedAt());
    }
}
