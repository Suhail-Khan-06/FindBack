package com.findback.moderation;

import com.findback.auth.UserPrincipal;
import com.findback.claim.ClaimDtos.ClaimDetail;
import com.findback.claim.ClaimDtos.ClaimSummary;
import com.findback.claim.ClaimService;
import com.findback.claim.ClaimStatus;
import com.findback.common.PageResponse;
import com.findback.moderation.ModerationDtos.AdminReportDto;
import com.findback.moderation.ModerationDtos.AdminStats;
import com.findback.moderation.ModerationDtos.AdminUserDto;
import com.findback.moderation.ModerationDtos.AuditDto;
import com.findback.moderation.ModerationDtos.FlagDto;
import com.findback.moderation.ModerationDtos.NoteRequest;
import com.findback.moderation.ModerationDtos.ReasonRequest;
import com.findback.report.ReportStatus;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Moderator endpoints. Protected twice: the URL rule in SecurityConfig and method security here,
 * so a future routing mistake cannot expose them.
 */
@RestController
@Validated
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Administration")
public class AdminController {

    private final ModerationService moderation;
    private final StatsService stats;
    private final ClaimService claimService;

    public AdminController(ModerationService moderation, StatsService stats, ClaimService claimService) {
        this.moderation = moderation;
        this.stats = stats;
        this.claimService = claimService;
    }

    @GetMapping("/stats")
    public AdminStats stats() {
        return stats.adminStats();
    }

    @GetMapping("/flags")
    public PageResponse<FlagDto> flags(@RequestParam(defaultValue = "OPEN") FlagStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return moderation.flags(status, page, size);
    }

    @PostMapping("/flags/{id}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismissFlag(@PathVariable Long id, @Valid @RequestBody(required = false) NoteRequest body,
            @AuthenticationPrincipal UserPrincipal admin) {
        moderation.dismissFlag(id, body == null ? null : body.note(), admin);
    }

    @GetMapping("/reports")
    public PageResponse<AdminReportDto> reports(@RequestParam(required = false) ReportStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return moderation.reports(status, page, size);
    }

    @PostMapping("/reports/{id}/remove")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeReport(@PathVariable Long id, @Valid @RequestBody ReasonRequest body,
            @AuthenticationPrincipal UserPrincipal admin) {
        moderation.removeReport(id, body.reason(), admin);
    }

    @PostMapping("/reports/{id}/restore")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void restoreReport(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin) {
        moderation.restoreReport(id, admin);
    }

    @GetMapping("/users")
    public PageResponse<AdminUserDto> users(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return moderation.users(q, page, size);
    }

    @PostMapping("/users/{id}/suspend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void suspend(@PathVariable Long id, @Valid @RequestBody ReasonRequest body,
            @AuthenticationPrincipal UserPrincipal admin) {
        moderation.suspend(id, body.reason(), admin);
    }

    @PostMapping("/users/{id}/reinstate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reinstate(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin) {
        moderation.reinstate(id, admin);
    }

    @GetMapping("/claims")
    public PageResponse<ClaimSummary> claims(@RequestParam(defaultValue = "APPROVED") ClaimStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size,
            @AuthenticationPrincipal UserPrincipal admin) {
        return claimService.byStatus(status, page, size, admin);
    }

    @PostMapping("/claims/{id}/revoke")
    public ClaimDetail revoke(@PathVariable Long id, @Valid @RequestBody ReasonRequest body,
            @AuthenticationPrincipal UserPrincipal admin) {
        return claimService.revoke(id, body.reason(), admin);
    }

    @GetMapping("/audit")
    public PageResponse<AuditDto> audit(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int size) {
        return moderation.audit(page, size);
    }
}
