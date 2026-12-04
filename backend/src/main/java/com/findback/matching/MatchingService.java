package com.findback.matching;

import com.findback.auth.UserPrincipal;
import com.findback.common.ApiException;
import com.findback.config.FindBackProperties;
import com.findback.notification.NotificationService;
import com.findback.notification.NotificationType;
import com.findback.report.Report;
import com.findback.report.ReportDtos;
import com.findback.report.ReportRepository;
import com.findback.report.ReportSavedEvent;
import com.findback.report.ReportStatus;
import com.findback.report.ReportType;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class MatchingService {

    private static final Logger log = LoggerFactory.getLogger(MatchingService.class);
    /** Cap on notifications per report save, so one vague report cannot spam many users. */
    private static final int MAX_NOTIFIED_PAIRS_PER_SAVE = 3;

    private final ReportRepository reports;
    private final MatchSuggestionRepository suggestions;
    private final NotificationService notifications;
    private final MatchingEngine engine;

    public MatchingService(ReportRepository reports, MatchSuggestionRepository suggestions,
            NotificationService notifications, FindBackProperties properties) {
        this.reports = reports;
        this.suggestions = suggestions;
        this.notifications = notifications;
        this.engine = new MatchingEngine(MatchingSettings.from(properties.matching()));
    }

    /** Live, ranked suggestions for one of the viewer's reports (or any report, for administrators). */
    @Transactional(readOnly = true)
    public List<MatchDto> matchesFor(Long reportId, UserPrincipal viewer) {
        Report report = reports.findWithOwnerById(reportId).orElseThrow(() -> ApiException.notFound("Report"));
        if (!report.isOwnedBy(viewer.id()) && !viewer.isAdmin()) {
            throw ApiException.forbidden("Suggested matches are only visible to the person who posted the report");
        }
        if (report.getStatus() != ReportStatus.ACTIVE) {
            return List.of();
        }
        return rank(report).stream()
                .map(m -> MatchDto.of(ReportDtos.summary(m.report()), m.result()))
                .toList();
    }

    /** Number of current suggestions for a report (used by the dashboard). */
    @Transactional(readOnly = true)
    public int countMatches(Report report) {
        return report.getStatus() == ReportStatus.ACTIVE ? rank(report).size() : 0;
    }

    /**
     * After a report is saved and committed, record any newly suggested pairs and notify both owners
     * once per pair. Runs in its own transaction so a matching failure can never undo the report itself.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onReportSaved(ReportSavedEvent event) {
        try {
            recordNewSuggestions(event.reportId());
        } catch (RuntimeException e) {
            log.warn("Matching failed for report {}", event.reportId(), e);
        }
    }

    void recordNewSuggestions(Long reportId) {
        Report subject = reports.findWithOwnerById(reportId).orElse(null);
        if (subject == null || subject.getStatus() != ReportStatus.ACTIVE) {
            return;
        }
        int notified = 0;
        for (RankedReport match : rank(subject)) {
            Report lost = subject.getType() == ReportType.LOST ? subject : match.report();
            Report found = subject.getType() == ReportType.LOST ? match.report() : subject;
            if (suggestions.existsByLostReportIdAndFoundReportId(lost.getId(), found.getId())) {
                continue;
            }
            suggestions.save(new MatchSuggestion(lost.getId(), found.getId(), match.result().score()));
            if (notified++ < MAX_NOTIFIED_PAIRS_PER_SAVE) {
                notifyOwners(lost, found, match.result());
            }
        }
    }

    private void notifyOwners(Report lost, Report found, MatchResult result) {
        notifications.notify(lost.getOwner().getId(), NotificationType.MATCH_FOUND,
                "Possible match for your lost " + lost.getTitle(),
                result.tier().label() + ": a found item reported at " + found.getLocation().getName()
                        + ". Review the match and submit a claim if it is yours.",
                "/items/" + lost.getId() + "/matches");
        notifications.notify(found.getOwner().getId(), NotificationType.MATCH_FOUND,
                "Your found " + found.getTitle() + " may match a lost report",
                "Someone reported losing a similar item. They can now submit an ownership claim for you to review.",
                "/items/" + found.getId() + "/matches");
    }

    private record RankedReport(Report report, MatchResult result) {}

    private List<RankedReport> rank(Report subject) {
        List<Report> candidates = loadCandidates(subject);
        Map<Long, Report> byId = candidates.stream().collect(Collectors.toMap(Report::getId, Function.identity()));
        return engine.suggest(MatchableItem.from(subject), candidates.stream().map(MatchableItem::from).toList())
                .stream()
                .map(m -> new RankedReport(byId.get(m.candidate().id()), m.result()))
                .toList();
    }

    /** Database-side pre-filter with a window wide enough for the engine's exact time rules. */
    private List<Report> loadCandidates(Report subject) {
        MatchingSettings s = engine.settings();
        Duration slack = Duration.ofHours(s.reportingToleranceHours() + 2L * MatchingSettings.UNKNOWN_TIME_WIDENING_HOURS);
        Duration maxDelay = Duration.ofDays(s.maxDaysAfterLoss());
        Instant at = subject.getOccurredAt();
        Instant from = subject.getType() == ReportType.LOST ? at.minus(slack) : at.minus(maxDelay);
        Instant to = subject.getType() == ReportType.LOST ? at.plus(maxDelay) : at.plus(slack);
        return reports.findMatchCandidates(subject.getType().opposite(), subject.getCategory().compatibleCategories(),
                subject.getOwner().getId(), from, to);
    }
}
