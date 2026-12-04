package com.findback.claim;

import com.findback.audit.AuditService;
import com.findback.auth.UserPrincipal;
import com.findback.claim.ClaimDtos.Actions;
import com.findback.claim.ClaimDtos.ClaimDetail;
import com.findback.claim.ClaimDtos.ClaimSummary;
import com.findback.claim.ClaimDtos.CollectionPoint;
import com.findback.claim.ClaimDtos.Handover;
import com.findback.claim.ClaimDtos.SubmitClaim;
import com.findback.claim.ClaimDtos.ViewerRole;
import com.findback.common.ApiException;
import com.findback.common.PageResponse;
import com.findback.location.CampusLocationRepository;
import com.findback.notification.NotificationService;
import com.findback.notification.NotificationType;
import com.findback.report.Report;
import com.findback.report.ReportDtos;
import com.findback.report.ReportRepository;
import com.findback.report.ReportStatus;
import com.findback.report.ReportType;
import com.findback.user.User;
import com.findback.user.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimService {

    private static final Logger log = LoggerFactory.getLogger(ClaimService.class);
    /** Anti-abuse: a single account cannot fire off claims on every found item. */
    static final int MAX_CLAIMS_PER_DAY = 10;

    private final ClaimRepository claims;
    private final ReportRepository reports;
    private final UserRepository users;
    private final CampusLocationRepository locations;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public ClaimService(ClaimRepository claims, ReportRepository reports, UserRepository users,
            CampusLocationRepository locations, NotificationService notifications, AuditService audit, Clock clock) {
        this.claims = claims;
        this.reports = reports;
        this.users = users;
        this.locations = locations;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    // --- Submission -----------------------------------------------------------------------------

    @Transactional
    public ClaimDetail submit(Long reportId, SubmitClaim request, UserPrincipal principal) {
        Report report = reports.findWithOwnerById(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        if (report.getType() != ReportType.FOUND || !report.isPubliclyVisible()) {
            throw ApiException.badRequest("NOT_CLAIMABLE", "Only found items can be claimed");
        }
        if (report.isOwnedBy(principal.id())) {
            throw ApiException.forbidden("You cannot claim an item you reported as found");
        }
        report.requireStatus(EnumSet.of(ReportStatus.ACTIVE), "This item is no longer accepting claims");
        if (claims.existsByReportIdAndClaimantIdAndStatusIn(reportId, principal.id(),
                EnumSet.of(ClaimStatus.PENDING, ClaimStatus.APPROVED))) {
            throw ApiException.conflict("DUPLICATE_CLAIM", "You already have an open claim on this item");
        }
        Instant since = clock.instant().minus(Duration.ofDays(1));
        if (claims.countByClaimantIdAndCreatedAtAfter(principal.id(), since) >= MAX_CLAIMS_PER_DAY) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "You have submitted too many claims today. Try again tomorrow.");
        }
        Report lostReport = resolveLostReport(request.lostReportId(), principal);
        User claimant = users.getReferenceById(principal.id());
        Claim claim = new Claim(report, claimant, lostReport, request.verificationAnswer().strip(),
                blankToNull(request.supportingDetails()));
        try {
            claims.saveAndFlush(claim);
        } catch (DataIntegrityViolationException e) {
            // Two simultaneous submissions by the same person: the partial unique index decides.
            throw ApiException.conflict("DUPLICATE_CLAIM", "You already have an open claim on this item");
        }
        notifications.notify(report.getOwner().getId(), NotificationType.CLAIM_RECEIVED,
                "New ownership claim for " + report.getTitle(),
                "Someone answered your verification question. Review their answer before approving.",
                "/claims/" + claim.getId());
        audit.record(principal.id(), "CLAIM_SUBMITTED", "CLAIM", claim.getId(), "report " + reportId);
        log.info("Claim submitted id={} report={}", claim.getId(), reportId);
        return detail(claims.findDetailedById(claim.getId()).orElseThrow(), principal);
    }

    private Report resolveLostReport(Long lostReportId, UserPrincipal principal) {
        if (lostReportId == null) {
            return null;
        }
        Report lost = reports.findWithOwnerById(lostReportId)
                .orElseThrow(() -> ApiException.badRequest("INVALID_LOST_REPORT", "Linked lost report not found"));
        if (!lost.isOwnedBy(principal.id()) || lost.getType() != ReportType.LOST) {
            throw ApiException.badRequest("INVALID_LOST_REPORT", "You can only link one of your own lost reports");
        }
        return lost;
    }

    // --- Decisions ------------------------------------------------------------------------------

    /**
     * Approves a claim. Concurrency control, in depth:
     * <ol>
     *   <li>{@code SELECT ... FOR UPDATE} on the report serialises decisions for the same item;</li>
     *   <li>the report must still be ACTIVE (a concurrent approval moves it to HANDOVER_PENDING);</li>
     *   <li>the partial unique index {@code ux_claims_one_approved_per_report} rejects any second approval
     *       that slipped past the application checks.</li>
     * </ol>
     */
    @Transactional
    public ClaimDetail approve(Long claimId, String note, UserPrincipal finder) {
        Locked locked = lockForUpdate(claimId, finder);
        Claim claim = locked.claim();
        Report report = locked.report();
        requireFinder(report, finder, "Only the finder can approve this claim");
        if (report.getStatus() != ReportStatus.ACTIVE || claims.existsByReportIdAndStatus(report.getId(), ClaimStatus.APPROVED)) {
            throw ApiException.conflict("ALREADY_APPROVED", "Another claim for this item has already been approved");
        }
        claim.approve(blankToNull(note), clock.instant());
        report.startHandover();
        claims.flush();
        notifications.notify(claim.getClaimant().getId(), NotificationType.CLAIM_APPROVED,
                "Your claim for " + report.getTitle() + " was approved",
                "Arrange a safe handover at a campus help desk using the claim chat, then confirm once you have the item.",
                "/claims/" + claim.getId());
        audit.record(finder.id(), "CLAIM_APPROVED", "CLAIM", claim.getId(), "report " + report.getId());
        log.info("Claim approved id={} report={}", claim.getId(), report.getId());
        return detail(claim, finder);
    }

    @Transactional
    public ClaimDetail reject(Long claimId, String note, UserPrincipal finder) {
        Locked locked = lockForUpdate(claimId, finder);
        Claim claim = locked.claim();
        Report report = locked.report();
        requireFinder(report, finder, "Only the finder can reject this claim");
        claim.reject(blankToNull(note), clock.instant());
        audit.record(finder.id(), "CLAIM_REJECTED", "CLAIM", claim.getId(), "report " + report.getId());
        notifications.notify(claim.getClaimant().getId(), NotificationType.CLAIM_REJECTED,
                "Your claim for " + report.getTitle() + " was not approved",
                note == null || note.isBlank() ? "The finder could not verify ownership from your answer." : note,
                "/claims/" + claim.getId());
        return detail(claim, finder);
    }

    @Transactional
    public ClaimDetail withdraw(Long claimId, UserPrincipal claimant) {
        Locked locked = lockForUpdate(claimId, claimant);
        Claim claim = locked.claim();
        Report report = locked.report();
        if (!claim.getClaimant().getId().equals(claimant.id())) {
            throw ApiException.forbidden("Only the claimant can withdraw this claim");
        }
        boolean wasApproved = claim.getStatus() == ClaimStatus.APPROVED;
        claim.withdraw(clock.instant());
        audit.record(claimant.id(), "CLAIM_WITHDRAWN", "CLAIM", claim.getId(), "report " + report.getId());
        if (wasApproved) {
            report.cancelHandover();
        }
        notifications.notify(report.getOwner().getId(), NotificationType.CLAIM_WITHDRAWN,
                "A claim for " + report.getTitle() + " was withdrawn",
                wasApproved ? "The approved claimant withdrew. The item is open for claims again."
                        : "The claimant withdrew their claim.",
                "/claims/" + claim.getId());
        return detail(claim, claimant);
    }

    /** Moderator dispute resolution: overturn an approval before the handover completes. */
    @Transactional
    public ClaimDetail revoke(Long claimId, String reason, UserPrincipal moderator) {
        if (!moderator.isAdmin()) {
            throw ApiException.forbidden("Only moderators can revoke approvals");
        }
        Locked locked = lockForUpdate(claimId, moderator);
        Claim claim = locked.claim();
        Report report = locked.report();
        claim.revoke(reason, clock.instant());
        report.cancelHandover();
        audit.record(moderator.id(), "CLAIM_REVOKED", "CLAIM", claim.getId(), reason);
        String body = "A moderator reversed the approval: " + reason;
        notifications.notify(claim.getClaimant().getId(), NotificationType.MODERATION,
                "Claim approval reversed for " + report.getTitle(), body, "/claims/" + claim.getId());
        notifications.notify(report.getOwner().getId(), NotificationType.MODERATION,
                "Claim approval reversed for " + report.getTitle(), body, "/claims/" + claim.getId());
        return detail(claim, moderator);
    }

    // --- Handover -------------------------------------------------------------------------------

    /**
     * Each party confirms the physical handover. Only when both have confirmed is the item marked
     * RETURNED; the claimant's linked lost report is resolved and any other pending claims are closed.
     */
    @Transactional
    public ClaimDetail confirmHandover(Long claimId, UserPrincipal viewer) {
        Locked locked = lockForUpdate(claimId, viewer);
        Claim claim = locked.claim();
        Report report = locked.report();
        Claim.Party party;
        if (report.isOwnedBy(viewer.id())) {
            party = Claim.Party.FINDER;
        } else if (claim.getClaimant().getId().equals(viewer.id())) {
            party = Claim.Party.CLAIMANT;
        } else {
            throw ApiException.forbidden("Only the finder and the claimant can confirm the handover");
        }
        Instant now = clock.instant();
        boolean completed = claim.confirmHandover(party, now);
        if (completed) {
            completeRecovery(claim, report, now);
        } else {
            Long otherParty = party == Claim.Party.FINDER ? claim.getClaimant().getId() : report.getOwner().getId();
            notifications.notify(otherParty, NotificationType.HANDOVER_CONFIRMED,
                    "Handover confirmed for " + report.getTitle(),
                    (party == Claim.Party.FINDER ? "The finder" : "The claimant")
                            + " confirmed the handover. Please confirm too once the item has changed hands.",
                    "/claims/" + claim.getId());
        }
        return detail(claim, viewer);
    }

    private void completeRecovery(Claim claim, Report report, Instant now) {
        report.markReturned(now);
        Report lost = claim.getLostReport();
        if (lost != null && EnumSet.of(ReportStatus.ACTIVE, ReportStatus.CLOSED).contains(lost.getStatus())) {
            lost.markReturned(now);
        }
        for (Claim other : claims.findByReportIdAndStatus(report.getId(), ClaimStatus.PENDING)) {
            other.reject("The item has been returned to its owner.", now);
            notifications.notify(other.getClaimant().getId(), NotificationType.CLAIM_REJECTED,
                    "Claim closed for " + report.getTitle(),
                    "This item has been returned to another claimant after verification.",
                    "/claims/" + other.getId());
        }
        String title = report.getTitle() + " has been returned";
        notifications.notify(claim.getClaimant().getId(), NotificationType.ITEM_RETURNED, title,
                "Both of you confirmed the handover. Glad it found its way back!", "/history");
        notifications.notify(report.getOwner().getId(), NotificationType.ITEM_RETURNED, title,
                "Both of you confirmed the handover. Thank you for returning it!", "/history");
        audit.record(null, "ITEM_RETURNED", "REPORT", report.getId(), "claim " + claim.getId());
        log.info("Recovery completed claim={} report={}", claim.getId(), report.getId());
    }

    // --- Queries --------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public ClaimDetail get(Long claimId, UserPrincipal viewer) {
        return detail(loadForParticipant(claimId, viewer), viewer);
    }

    @Transactional(readOnly = true)
    public List<ClaimSummary> forReport(Long reportId, UserPrincipal viewer) {
        Report report = reports.findWithOwnerById(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        if (!report.isOwnedBy(viewer.id()) && !viewer.isAdmin()) {
            throw ApiException.forbidden("Only the finder can see claims on this item");
        }
        return claims.findByReportIdOrderByCreatedAtAsc(reportId).stream().map(c -> summary(c, viewer)).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<ClaimSummary> mine(UserPrincipal viewer, int page, int size) {
        return PageResponse.of(claims.findByClaimantId(viewer.id(),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"))), c -> summary(c, viewer));
    }

    /** Moderator view of claims in one status (approved claims are where disputes surface). */
    @Transactional(readOnly = true)
    public PageResponse<ClaimSummary> byStatus(ClaimStatus status, int page, int size, UserPrincipal moderator) {
        if (!moderator.isAdmin()) {
            throw ApiException.forbidden("Only moderators can list all claims");
        }
        return PageResponse.of(claims.findByStatus(status, PageRequest.of(page, size,
                Sort.by(Sort.Direction.DESC, "updatedAt", "id"))), c -> summary(c, moderator));
    }

    /** Loads a claim for its claimant, the item's finder or a moderator; anyone else gets 404. */
    Claim loadForParticipant(Long claimId, UserPrincipal viewer) {
        Claim claim = claims.findDetailedById(claimId).orElseThrow(() -> ApiException.notFound("Claim"));
        if (role(claim, viewer) == null) {
            throw ApiException.notFound("Claim");
        }
        return claim;
    }

    static ViewerRole role(Claim claim, UserPrincipal viewer) {
        if (claim.getClaimant().getId().equals(viewer.id())) {
            return ViewerRole.CLAIMANT;
        }
        if (claim.getReport().isOwnedBy(viewer.id())) {
            return ViewerRole.FINDER;
        }
        return viewer.isAdmin() ? ViewerRole.MODERATOR : null;
    }

    private record Locked(Claim claim, Report report) {}

    /**
     * Takes the item's row lock <em>before</em> loading the claim, so every decision on one item reads
     * the latest committed state. (Loading the claim first would cache a possibly stale report version.)
     */
    private Locked lockForUpdate(Long claimId, UserPrincipal viewer) {
        Long reportId = claims.findReportIdById(claimId).orElseThrow(() -> ApiException.notFound("Claim"));
        Report report = reports.findByIdForUpdate(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        return new Locked(loadForParticipant(claimId, viewer), report);
    }

    private static void requireFinder(Report report, UserPrincipal viewer, String message) {
        if (!report.isOwnedBy(viewer.id())) {
            throw ApiException.forbidden(message);
        }
    }

    ClaimSummary summary(Claim c, UserPrincipal viewer) {
        return new ClaimSummary(c.getId(), c.getStatus(), ReportDtos.summary(c.getReport()),
                c.getClaimant().publicName(), c.getReport().getOwner().publicName(), role(c, viewer),
                c.getCompletedAt() != null, c.getCreatedAt(), c.getUpdatedAt());
    }

    private ClaimDetail detail(Claim c, UserPrincipal viewer) {
        ViewerRole role = role(c, viewer);
        boolean pending = c.getStatus() == ClaimStatus.PENDING;
        boolean approvedOpen = c.getStatus() == ClaimStatus.APPROVED && c.getCompletedAt() == null;
        boolean alreadyConfirmed = (role == ViewerRole.FINDER && c.getFinderConfirmedAt() != null)
                || (role == ViewerRole.CLAIMANT && c.getClaimantConfirmedAt() != null);
        Actions actions = new Actions(
                role == ViewerRole.FINDER && pending && c.getReport().getStatus() == ReportStatus.ACTIVE,
                role == ViewerRole.FINDER && pending,
                role == ViewerRole.CLAIMANT && c.isOpen(),
                (role == ViewerRole.FINDER || role == ViewerRole.CLAIMANT) && approvedOpen && !alreadyConfirmed,
                (role == ViewerRole.FINDER || role == ViewerRole.CLAIMANT) && c.isOpen());
        List<CollectionPoint> points = locations.findAllByOrderBySortOrderAsc().stream()
                .filter(l -> l.isCollectionPoint()).map(l -> new CollectionPoint(l.getCode(), l.getName())).toList();
        return new ClaimDetail(c.getId(), c.getStatus(), ReportDtos.summary(c.getReport()),
                c.getReport().getVerificationQuestion(), c.getVerificationAnswer(), c.getSupportingDetails(),
                c.getLostReport() == null ? null : ReportDtos.summary(c.getLostReport()), c.getClaimant().publicName(),
                c.getReport().getOwner().publicName(), c.getDecisionNote(), c.getDecidedAt(),
                new Handover(c.getFinderConfirmedAt() != null, c.getClaimantConfirmedAt() != null, c.getCompletedAt()),
                role, actions, points, c.getCreatedAt());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
