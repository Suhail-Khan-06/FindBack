package com.findback.moderation;

import com.findback.audit.AuditEvent;
import com.findback.audit.AuditEventRepository;
import com.findback.audit.AuditService;
import com.findback.auth.UserPrincipal;
import com.findback.claim.Claim;
import com.findback.claim.ClaimRepository;
import com.findback.claim.ClaimStatus;
import com.findback.common.ApiException;
import com.findback.common.PageResponse;
import com.findback.moderation.ModerationDtos.AdminReportDto;
import com.findback.moderation.ModerationDtos.AdminUserDto;
import com.findback.moderation.ModerationDtos.AuditDto;
import com.findback.moderation.ModerationDtos.FlagDto;
import com.findback.notification.NotificationService;
import com.findback.notification.NotificationType;
import com.findback.report.Report;
import com.findback.report.ReportDtos;
import com.findback.report.ReportRepository;
import com.findback.report.ReportStatus;
import com.findback.user.Role;
import com.findback.user.User;
import com.findback.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ModerationService {

    private static final Logger log = LoggerFactory.getLogger(ModerationService.class);

    private final ReportFlagRepository flags;
    private final ReportRepository reports;
    private final UserRepository users;
    private final ClaimRepository claims;
    private final AuditEventRepository auditEvents;
    private final AuditService audit;
    private final NotificationService notifications;
    private final Clock clock;

    public ModerationService(ReportFlagRepository flags, ReportRepository reports, UserRepository users,
            ClaimRepository claims, AuditEventRepository auditEvents, AuditService audit,
            NotificationService notifications, Clock clock) {
        this.flags = flags;
        this.reports = reports;
        this.users = users;
        this.claims = claims;
        this.auditEvents = auditEvents;
        this.audit = audit;
        this.notifications = notifications;
        this.clock = clock;
    }

    // --- Community flags --------------------------------------------------------------------------

    @Transactional
    public void flag(Long reportId, FlagReason reason, String details, UserPrincipal reporter) {
        Report report = reports.findWithOwnerById(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        if (!report.isPubliclyVisible()) {
            throw ApiException.notFound("Report");
        }
        if (report.isOwnedBy(reporter.id())) {
            throw ApiException.badRequest("OWN_REPORT", "You cannot flag your own report");
        }
        if (flags.existsByReportIdAndReporterIdAndStatus(reportId, reporter.id(), FlagStatus.OPEN)) {
            throw ApiException.conflict("ALREADY_FLAGGED", "You have already flagged this report");
        }
        try {
            flags.saveAndFlush(new ReportFlag(report, users.getReferenceById(reporter.id()), reason,
                    details == null || details.isBlank() ? null : details.strip()));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("ALREADY_FLAGGED", "You have already flagged this report");
        }
        audit.record(reporter.id(), "REPORT_FLAGGED", "REPORT", reportId, reason.name());
    }

    @Transactional(readOnly = true)
    public PageResponse<FlagDto> flags(FlagStatus status, int page, int size) {
        return PageResponse.of(flags.findByStatus(status, PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"))), f -> new FlagDto(f.getId(),
                ReportDtos.summary(f.getReport()), f.getReport().getOwner().publicName(), f.getReporter().publicName(),
                f.getReason(), f.getDetails(), f.getStatus(), f.getResolutionNote(), f.getCreatedAt()));
    }

    @Transactional
    public void dismissFlag(Long flagId, String note, UserPrincipal moderator) {
        ReportFlag flag = flags.findById(flagId).orElseThrow(() -> ApiException.notFound("Flag"));
        if (flag.getStatus() != FlagStatus.OPEN) {
            throw ApiException.conflict("FLAG_CLOSED", "This flag has already been handled");
        }
        flag.close(FlagStatus.DISMISSED, moderator.id(), note, clock.instant());
        audit.record(moderator.id(), "FLAG_DISMISSED", "FLAG", flagId, note);
    }

    // --- Report moderation ------------------------------------------------------------------------

    @Transactional
    public void removeReport(Long reportId, String reason, UserPrincipal moderator) {
        Report report = reports.findByIdForUpdate(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        if (report.getStatus() == ReportStatus.HANDOVER_PENDING) {
            throw ApiException.conflict("HANDOVER_IN_PROGRESS",
                    "A handover is in progress. Revoke the approved claim before removing this report.");
        }
        report.remove(reason);
        Instant now = clock.instant();
        for (ReportFlag flag : flags.findByReportIdAndStatus(reportId, FlagStatus.OPEN)) {
            flag.close(FlagStatus.RESOLVED, moderator.id(), "Report removed: " + reason, now);
        }
        for (Claim claim : claims.findByReportIdAndStatus(reportId, ClaimStatus.PENDING)) {
            claim.reject("The report was removed by a moderator.", now);
        }
        notifications.notify(report.getOwner().getId(), NotificationType.MODERATION,
                "Your report \"" + report.getTitle() + "\" was removed",
                "A moderator removed it: " + reason, "/items/" + reportId);
        audit.record(moderator.id(), "REPORT_REMOVED", "REPORT", reportId, reason);
        log.info("Report {} removed by moderator {}", reportId, moderator.id());
    }

    @Transactional
    public void restoreReport(Long reportId, UserPrincipal moderator) {
        Report report = reports.findByIdForUpdate(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        report.restore();
        audit.record(moderator.id(), "REPORT_RESTORED", "REPORT", reportId, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminReportDto> reports(ReportStatus status, int page, int size) {
        Set<ReportStatus> statuses = status == null ? EnumSet.allOf(ReportStatus.class) : EnumSet.of(status);
        Page<Report> result = reports.findByStatusIn(statuses, PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        return PageResponse.of(result, r -> new AdminReportDto(ReportDtos.summary(r), r.getOwner().getId(),
                r.getOwner().publicName(), r.getStatusNote()));
    }

    // --- Users ------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public PageResponse<AdminUserDto> users(String query, int page, int size) {
        String q = query == null || query.isBlank() ? null : query.strip();
        return PageResponse.of(users.search(q, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"))),
                u -> new AdminUserDto(u.getId(), u.getEmail(), u.getDisplayName(), u.getRole(), u.getStatus(),
                        u.getSuspensionReason(), u.getCreatedAt(), u.getLastLoginAt()));
    }

    @Transactional
    public void suspend(Long userId, String reason, UserPrincipal moderator) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (user.getId().equals(moderator.id()) || user.getRole() == Role.ADMIN) {
            throw ApiException.badRequest("CANNOT_SUSPEND", "Administrators cannot be suspended here");
        }
        user.suspend(reason);
        audit.record(moderator.id(), "USER_SUSPENDED", "USER", userId, reason);
    }

    @Transactional
    public void reinstate(Long userId, UserPrincipal moderator) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        user.reinstate();
        audit.record(moderator.id(), "USER_REINSTATED", "USER", userId, null);
    }

    // --- Audit ------------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public PageResponse<AuditDto> audit(int page, int size) {
        Page<AuditEvent> events = auditEvents.findAll(PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        Set<Long> actorIds = events.getContent().stream().map(AuditEvent::getActorId)
                .filter(id -> id != null).collect(Collectors.toSet());
        Map<Long, User> actors = users.findAllById(actorIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return PageResponse.of(events, e -> new AuditDto(e.getId(), e.getActorId(),
                e.getActorId() == null || !actors.containsKey(e.getActorId()) ? "System"
                        : actors.get(e.getActorId()).getDisplayName(),
                e.getAction(), e.getTargetType(), e.getTargetId(), e.getDetails(), e.getCreatedAt()));
    }
}
