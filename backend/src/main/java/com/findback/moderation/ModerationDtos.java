package com.findback.moderation;

import com.findback.report.ReportDtos.ReportSummary;
import com.findback.user.Role;
import com.findback.user.UserStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class ModerationDtos {

    private ModerationDtos() {}

    public record FlagRequest(@NotNull(message = "Choose a reason") FlagReason reason,
            @Size(max = 500, message = "Details must be at most 500 characters") String details) {}

    public record ReasonRequest(@NotBlank(message = "Give a reason") @Size(max = 300) String reason) {}

    public record NoteRequest(@Size(max = 300) String note) {}

    public record FlagDto(Long id, ReportSummary report, String reportOwnerName, String reporterName, FlagReason reason,
            String details, FlagStatus status, String resolutionNote, Instant createdAt) {}

    public record AdminUserDto(Long id, String email, String displayName, Role role, UserStatus status,
            String suspensionReason, Instant createdAt, Instant lastLoginAt) {}

    public record AdminReportDto(ReportSummary report, Long ownerId, String ownerName, String statusNote) {}

    public record AuditDto(Long id, Long actorId, String actorName, String action, String targetType, Long targetId,
            String details, Instant createdAt) {}

    public record WeeklyPoint(String weekStart, long reports, long recoveries) {}

    public record CategoryCount(String category, long lost, long found) {}

    /** Every number is computed from persisted rows at request time. */
    public record AdminStats(long users, long suspendedUsers, long lostReports, long foundReports, long activeLost,
            long activeFound, long recoveries, long pendingClaims, long pendingHandovers, long rejectedClaims,
            long openFlags, long removedReports, Double averageHoursToRecovery, List<WeeklyPoint> weekly,
            List<CategoryCount> categories) {}

    public record PublicStats(long activeLost, long activeFound, long recoveries) {}
}
