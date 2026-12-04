package com.findback.dashboard;

import com.findback.auth.UserPrincipal;
import com.findback.dashboard.DashboardService.Dashboard;
import com.findback.dashboard.DashboardService.Recovery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/api/me/dashboard")
    @Operation(summary = "Personal overview: active reports, matches, claims, notifications, recoveries")
    public Dashboard dashboard(@AuthenticationPrincipal UserPrincipal user) {
        return dashboardService.dashboard(user);
    }

    @GetMapping("/api/me/history")
    @Operation(summary = "Completed recoveries you took part in, as finder or owner")
    public List<Recovery> history(@AuthenticationPrincipal UserPrincipal user) {
        return dashboardService.history(user);
    }
}
