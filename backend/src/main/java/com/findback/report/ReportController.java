package com.findback.report;

import com.findback.auth.UserPrincipal;
import com.findback.common.ApiException;
import com.findback.common.PageResponse;
import com.findback.report.ReportDtos.ReportDetail;
import com.findback.report.ReportDtos.ReportSummary;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Validated
@Tag(name = "Reports")
public class ReportController {

    public record StatusNote(@Size(max = 300) String note) {}

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/api/reports")
    @Operation(summary = "Search public reports (database-side filtering, sorting and pagination)")
    public PageResponse<ReportSummary> search(
            @RequestParam(required = false) ReportType type,
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(required = false) Set<Category> category,
            @RequestParam(required = false) @Size(max = 40) String location,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "NEWEST") ReportSearchCriteria.Sort sort,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
            @RequestParam(defaultValue = "12") @Min(1) @Max(50) int size) {
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "The start date must be before the end date");
        }
        return reportService.search(new ReportSearchCriteria(type, q, category, location, from, to, sort, page, size));
    }

    @GetMapping("/api/reports/{id}")
    @Operation(summary = "Report details (private fields only for the owner or administrators)")
    public ReportDetail get(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal viewer) {
        return reportService.get(id, viewer);
    }

    @PostMapping("/api/reports/lost")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Report a lost item")
    public ReportDetail reportLost(@Valid @RequestBody ReportForm form, @AuthenticationPrincipal UserPrincipal user) {
        return reportService.create(ReportType.LOST, form, user);
    }

    @PostMapping("/api/reports/found")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Report a found item (a private verification question is required)")
    public ReportDetail reportFound(@Valid @RequestBody ReportForm form, @AuthenticationPrincipal UserPrincipal user) {
        return reportService.create(ReportType.FOUND, form, user);
    }

    @PutMapping("/api/reports/{id}")
    @Operation(summary = "Edit your active report")
    public ReportDetail update(@PathVariable Long id, @Valid @RequestBody ReportForm form,
            @AuthenticationPrincipal UserPrincipal user) {
        return reportService.update(id, form, user);
    }

    @PostMapping("/api/reports/{id}/close")
    @Operation(summary = "Close your report (e.g. recovered elsewhere)")
    public ReportDetail close(@PathVariable Long id, @Valid @RequestBody(required = false) StatusNote body,
            @AuthenticationPrincipal UserPrincipal user) {
        return reportService.close(id, body == null ? null : body.note(), user);
    }

    @PostMapping("/api/reports/{id}/reopen")
    public ReportDetail reopen(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return reportService.reopen(id, user);
    }

    @PostMapping("/api/reports/{id}/archive")
    public ReportDetail archive(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return reportService.archive(id, user);
    }

    @PostMapping(value = "/api/reports/{id}/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a JPEG/PNG photo (re-encoded server-side; metadata stripped)")
    public ReportDetail uploadPhoto(@PathVariable Long id, @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal UserPrincipal user) throws IOException {
        return reportService.uploadPhoto(id, file.getBytes(), user);
    }

    @DeleteMapping("/api/reports/{id}/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePhoto(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        reportService.deletePhoto(id, user);
    }

    @GetMapping("/api/reports/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal viewer) {
        return reportService.photo(id, viewer)
                .map(img -> ResponseEntity.ok()
                        .contentType(MediaType.parseMediaType(img.contentType()))
                        .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePrivate())
                        .body(img.data()))
                .orElseThrow(() -> ApiException.notFound("Photo"));
    }

    @GetMapping("/api/me/reports")
    @Operation(summary = "Your own reports, grouped as active, resolved, archived or all")
    public PageResponse<ReportSummary> mine(@AuthenticationPrincipal UserPrincipal user,
            @RequestParam(defaultValue = "active") String group,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return reportService.mine(user, group, page, size);
    }
}
