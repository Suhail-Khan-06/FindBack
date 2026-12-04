package com.findback.moderation;

import com.findback.auth.UserPrincipal;
import com.findback.moderation.ModerationDtos.FlagRequest;
import com.findback.moderation.ModerationDtos.PublicStats;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Community")
public class FlagController {

    private final ModerationService moderation;
    private final StatsService stats;

    public FlagController(ModerationService moderation, StatsService stats) {
        this.moderation = moderation;
        this.stats = stats;
    }

    @PostMapping("/api/reports/{id}/flags")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Flag a report as spam, inappropriate, suspicious or exposing private data")
    public void flag(@PathVariable Long id, @Valid @RequestBody FlagRequest request,
            @AuthenticationPrincipal UserPrincipal user) {
        moderation.flag(id, request.reason(), request.details(), user);
    }

    @GetMapping("/api/meta/stats")
    @Operation(summary = "Live counts for the landing page, computed from the database")
    public PublicStats publicStats() {
        return stats.publicStats();
    }
}
