package com.findback.report;

import com.findback.audit.AuditService;
import com.findback.auth.UserPrincipal;
import com.findback.common.ApiException;
import com.findback.common.PageResponse;
import com.findback.config.FindBackProperties;
import com.findback.image.ImageProcessor;
import com.findback.image.ImageStorage;
import com.findback.location.CampusLocation;
import com.findback.location.CampusLocationRepository;
import com.findback.report.ReportDtos.ReportDetail;
import com.findback.report.ReportDtos.ReportSummary;
import com.findback.user.User;
import com.findback.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportService {

    private static final Logger log = LoggerFactory.getLogger(ReportService.class);
    private static final LocalTime UNKNOWN_TIME = LocalTime.NOON;

    private final ReportRepository reports;
    private final ReportSearchRepository search;
    private final CampusLocationRepository locations;
    private final UserRepository users;
    private final ImageProcessor imageProcessor;
    private final ImageStorage imageStorage;
    private final ApplicationEventPublisher events;
    private final AuditService audit;
    private final Clock clock;
    private final ZoneId zone;

    public ReportService(ReportRepository reports, ReportSearchRepository search, CampusLocationRepository locations,
            UserRepository users, ImageProcessor imageProcessor, ImageStorage imageStorage,
            ApplicationEventPublisher events, AuditService audit, Clock clock, FindBackProperties properties) {
        this.reports = reports;
        this.search = search;
        this.locations = locations;
        this.users = users;
        this.imageProcessor = imageProcessor;
        this.imageStorage = imageStorage;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
        this.zone = properties.zoneId();
    }

    // --- Commands -------------------------------------------------------------------------------

    @Transactional
    public ReportDetail create(ReportType type, ReportForm form, UserPrincipal principal) {
        User owner = users.findById(principal.id()).orElseThrow(() -> ApiException.notFound("User"));
        Report report = new Report(owner, type);
        apply(report, form);
        reports.save(report);
        events.publishEvent(new ReportSavedEvent(report.getId()));
        audit.record(principal.id(), "REPORT_CREATED", "REPORT", report.getId(), type + " " + report.getCategory());
        log.info("Report created id={} type={} category={}", report.getId(), type, report.getCategory());
        return ReportDtos.detail(report, true, true, true);
    }

    @Transactional
    public ReportDetail update(Long id, ReportForm form, UserPrincipal principal) {
        Report report = loadOwned(id, principal);
        report.requireStatus(EnumSet.of(ReportStatus.ACTIVE), "Only active reports can be edited");
        apply(report, form);
        reports.flush();
        events.publishEvent(new ReportSavedEvent(report.getId()));
        return ReportDtos.detail(report, true, true, true);
    }

    @Transactional
    public ReportDetail close(Long id, String note, UserPrincipal principal) {
        Report report = loadOwned(id, principal);
        report.close(blankToNull(note), clock.instant());
        audit.record(principal.id(), "REPORT_CLOSED", "REPORT", id, null);
        return ReportDtos.detail(report, true, true, true);
    }

    @Transactional
    public ReportDetail reopen(Long id, UserPrincipal principal) {
        Report report = loadOwned(id, principal);
        report.reopen();
        events.publishEvent(new ReportSavedEvent(report.getId()));
        return ReportDtos.detail(report, true, true, true);
    }

    @Transactional
    public ReportDetail archive(Long id, UserPrincipal principal) {
        Report report = loadOwned(id, principal);
        report.archive();
        return ReportDtos.detail(report, true, true, true);
    }

    @Transactional
    public ReportDetail uploadPhoto(Long id, byte[] upload, UserPrincipal principal) {
        Report report = loadOwned(id, principal);
        report.requireStatus(EnumSet.of(ReportStatus.ACTIVE), "Photos can only be changed on active reports");
        byte[] jpeg = imageProcessor.process(upload);
        String key = UUID.randomUUID() + ".jpg";
        imageStorage.store(key, jpeg, "image/jpeg");
        String previous = report.getPhotoKey();
        report.setPhotoKey(key);
        if (previous != null) {
            imageStorage.delete(previous);
        }
        return ReportDtos.detail(report, true, true, true);
    }

    @Transactional
    public void deletePhoto(Long id, UserPrincipal principal) {
        Report report = loadOwned(id, principal);
        if (report.getPhotoKey() != null) {
            imageStorage.delete(report.getPhotoKey());
            report.setPhotoKey(null);
        }
    }

    // --- Queries --------------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public ReportDetail get(Long id, UserPrincipal viewer) {
        Report report = loadVisible(id, viewer);
        boolean isOwner = viewer != null && report.isOwnedBy(viewer.id());
        boolean ownerOrAdmin = isOwner || (viewer != null && viewer.isAdmin());
        return ReportDtos.detail(report, ownerOrAdmin, isOwner, viewer != null);
    }

    @Transactional(readOnly = true)
    public Optional<ImageStorage.StoredImage> photo(Long id, UserPrincipal viewer) {
        Report report = loadVisible(id, viewer);
        return Optional.ofNullable(report.getPhotoKey()).flatMap(imageStorage::load);
    }

    @Transactional(readOnly = true)
    public ReportSearchPage search(ReportSearchCriteria criteria) {
        ReportSearchRepository.IdPage page = search.search(criteria, zone);
        Map<Long, Report> byId = reports.findAllWithOwnerByIdIn(page.ids()).stream()
                .collect(Collectors.toMap(Report::getId, Function.identity()));
        List<ReportSummary> content = page.ids().stream().map(byId::get).filter(r -> r != null)
                .map(ReportDtos::summary).toList();
        return ReportSearchPage.of(content, criteria.page(), criteria.size(), page.total(), page.totalIsLowerBound());
    }

    @Transactional(readOnly = true)
    public PageResponse<ReportSummary> mine(UserPrincipal principal, String group, int page, int size) {
        EnumSet<ReportStatus> statuses = switch (group == null ? "active" : group) {
            case "resolved" -> EnumSet.of(ReportStatus.RETURNED, ReportStatus.CLOSED);
            case "archived" -> EnumSet.of(ReportStatus.ARCHIVED, ReportStatus.REMOVED);
            case "all" -> EnumSet.allOf(ReportStatus.class);
            default -> EnumSet.of(ReportStatus.ACTIVE, ReportStatus.HANDOVER_PENDING);
        };
        return PageResponse.of(reports.findByOwnerIdAndStatusIn(principal.id(), statuses,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"))), ReportDtos::summary);
    }

    // --- Helpers --------------------------------------------------------------------------------

    /** Loads a report the viewer may see; hidden reports are reported as "not found" to avoid leaking existence. */
    public Report loadVisible(Long id, UserPrincipal viewer) {
        Report report = reports.findWithOwnerById(id).orElseThrow(() -> ApiException.notFound("Report"));
        boolean privileged = viewer != null && (viewer.isAdmin() || report.isOwnedBy(viewer.id()));
        if (!report.isPubliclyVisible() && !privileged) {
            throw ApiException.notFound("Report");
        }
        return report;
    }

    private Report loadOwned(Long id, UserPrincipal principal) {
        Report report = reports.findWithOwnerById(id).orElseThrow(() -> ApiException.notFound("Report"));
        if (!report.isOwnedBy(principal.id())) {
            if (report.isPubliclyVisible()) {
                throw ApiException.forbidden("Only the person who posted this report can change it");
            }
            throw ApiException.notFound("Report");
        }
        return report;
    }

    private void apply(Report report, ReportForm form) {
        SensitiveDataGuard.requireNoSensitiveData("title", form.title());
        SensitiveDataGuard.requireNoSensitiveData("brand", form.brand());
        SensitiveDataGuard.requireNoSensitiveData("description", form.description());
        SensitiveDataGuard.requireNoSensitiveData("location detail", form.locationDetail());
        CampusLocation location = locations.findById(form.locationCode())
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_LOCATION", "Choose a location from the list"));
        LocalDate today = LocalDate.now(clock.withZone(zone));
        if (form.occurredDate().isAfter(today) || form.occurredDate().isBefore(today.minusYears(1))) {
            throw ApiException.badRequest("INVALID_DATE", "The date must be within the past year");
        }
        String question = blankToNull(form.verificationQuestion());
        if (report.getType() == ReportType.FOUND && (question == null || question.length() < 10)) {
            throw ApiException.badRequest("QUESTION_REQUIRED",
                    "Add a verification question (at least 10 characters) that only the real owner can answer");
        }
        boolean timeKnown = form.occurredTime() != null;
        Instant occurredAt = form.occurredDate().atTime(timeKnown ? form.occurredTime() : UNKNOWN_TIME)
                .atZone(zone).toInstant();
        if (occurredAt.isAfter(clock.instant().plusSeconds(300))) {
            throw ApiException.badRequest("INVALID_DATE", "The time cannot be in the future");
        }
        report.updateDetails(form.title().strip(), form.category(), blankToNull(form.brand()), form.color(),
                form.description().strip(), location, blankToNull(form.locationDetail()), occurredAt, timeKnown,
                question, blankToNull(form.privateNotes()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
