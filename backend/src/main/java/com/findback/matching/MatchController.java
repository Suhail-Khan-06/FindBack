package com.findback.matching;

import com.findback.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Matching")
public class MatchController {

    private final MatchingService matchingService;

    public MatchController(MatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @GetMapping("/api/reports/{id}/matches")
    @Operation(summary = "Ranked, explained match suggestions for one of your reports")
    public List<MatchDto> matches(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal user) {
        return matchingService.matchesFor(id, user);
    }
}
