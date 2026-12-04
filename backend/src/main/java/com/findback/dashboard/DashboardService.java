package com.findback.dashboard;

import com.findback.auth.UserPrincipal;
import com.findback.claim.Claim;
import com.findback.claim.ClaimRepository;
import com.findback.claim.ClaimStatus;
import com.findback.matching.MatchingService;
import com.findback.notification.NotificationService;
import com.findback.notification.NotificationService.NotificationDto;
import com.findback.report.Report;
import com.findback.report.ReportDtos;
import com.findback.report.ReportDtos.ReportSummary;
import com.findback.report.ReportRepository;
import com.findback.report.ReportStatus;
import com.findback.report.ReportType;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Personal overview. Every figure is derived from the user's persisted reports, claims and notifications. */
@Service
public class DashboardService {

    public record ActiveReport(ReportSummary report, int matchCount, long pendingClaims) {}

    public record Dashboard(long activeLost, long activeFound, long suggestedMatches, long claimsToReview,
            long myPendingClaims, long handoversInProgress, long unreadNotifications, long returnedItems,
            List<ActiveReport> activeReports, List<NotificationDto> recentActivity) {}

    public record Recovery(Long claimId, ReportSummary item, String role, String otherPartyName,
            Instant reportedAt, Instant completedAt, double hoursToRecovery) {}

    private final ReportRepository reports;
    private final ClaimRepository claims;
    private final MatchingService matching;
    private final NotificationService notifications;

    public DashboardService(ReportRepository reports, ClaimRepository claims, MatchingService matching,
            NotificationService notifications) {
        this.reports = reports;
        this.claims = claims;
        this.matching = matching;
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard(UserPrincipal user) {
        List<Report> active = reports.findByOwnerIdAndStatusIn(user.id(),
                EnumSet.of(ReportStatus.ACTIVE, ReportStatus.HANDOVER_PENDING),
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt", "id"))).getContent();
        List<ActiveReport> activeReports = active.stream().map(r -> new ActiveReport(ReportDtos.summary(r),
                matching.countMatches(r),
                r.getType() == ReportType.FOUND ? claims.findByReportIdAndStatus(r.getId(), ClaimStatus.PENDING).size() : 0))
                .toList();
        long handovers = claims.countForFinder(user.id(), ClaimStatus.APPROVED)
                + claims.countByClaimantIdAndStatus(user.id(), ClaimStatus.APPROVED)
                - claims.findCompletedInvolving(user.id()).size();
        return new Dashboard(
                active.stream().filter(r -> r.getType() == ReportType.LOST).count(),
                active.stream().filter(r -> r.getType() == ReportType.FOUND).count(),
                activeReports.stream().mapToLong(ActiveReport::matchCount).sum(),
                claims.countForFinder(user.id(), ClaimStatus.PENDING),
                claims.countByClaimantIdAndStatus(user.id(), ClaimStatus.PENDING),
                Math.max(0, handovers),
                notifications.unreadCount(user.id()),
                claims.findCompletedInvolving(user.id()).size(),
                activeReports,
                notifications.list(user.id(), false, 0, 8).content());
    }

    @Transactional(readOnly = true)
    public List<Recovery> history(UserPrincipal user) {
        return claims.findCompletedInvolving(user.id()).stream().map(c -> recovery(c, user)).toList();
    }

    private static Recovery recovery(Claim c, UserPrincipal user) {
        boolean finder = c.getReport().isOwnedBy(user.id());
        Instant reportedAt = c.getLostReport() != null && !finder ? c.getLostReport().getCreatedAt()
                : c.getReport().getCreatedAt();
        double hours = Duration.between(reportedAt, c.getCompletedAt()).toMinutes() / 60.0;
        return new Recovery(c.getId(), ReportDtos.summary(c.getReport()), finder ? "FINDER" : "OWNER",
                finder ? c.getClaimant().publicName() : c.getReport().getOwner().publicName(), reportedAt,
                c.getCompletedAt(), Math.round(hours * 10) / 10.0);
    }
}
