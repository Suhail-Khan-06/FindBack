package com.findback.moderation;

import static com.findback.support.Fixtures.as;
import static com.findback.support.Fixtures.form;
import static com.findback.support.Fixtures.principal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.findback.claim.ClaimDtos.SubmitClaim;
import com.findback.claim.ClaimService;
import com.findback.report.Category;
import com.findback.support.Fixtures;
import com.findback.support.IntegrationTest;
import com.findback.user.User;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

class ModerationIntegrationTest extends IntegrationTest {

    @Autowired
    private ClaimService claimService;

    private User admin;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        admin = fixtures.admin("Campus Moderator");
        alice = fixtures.user("Alice Thomas");
        bob = fixtures.user("Bob Mathew");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/admin/stats", "/api/admin/flags", "/api/admin/users", "/api/admin/reports",
            "/api/admin/claims", "/api/admin/audit"})
    void regularUsersCannotUseAdminEndpoints(String path) throws Exception {
        mvc.perform(get(path).with(as(alice))).andExpect(status().isForbidden());
        mvc.perform(get(path).with(as(admin))).andExpect(status().isOk());
    }

    @Test
    void regularUsersCannotModerate() throws Exception {
        Long reportId = fixtures.lost(bob, form("Wallet")).id();
        mvc.perform(post("/api/admin/reports/{id}/remove", reportId).with(as(alice)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"spam\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/users/{id}/suspend", bob.getId()).with(as(alice)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"spam\"}"))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("select status from reports where id = ?", String.class, reportId))
                .isEqualTo("ACTIVE");
    }

    @Test
    void flagAndRemoveWorkflow() throws Exception {
        Long reportId = fixtures.found(bob, form("Cheap phones for sale").category(Category.ELECTRONICS)
                .description("Selling refurbished phones, message me")).id();
        mvc.perform(post("/api/reports/{id}/flags", reportId).with(as(alice)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"SPAM\",\"details\":\"Advert\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/reports/{id}/flags", reportId).with(as(alice)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"SPAM\"}"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/reports/{id}/flags", reportId).with(as(bob)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"SPAM\"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/admin/flags").with(as(admin)))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].report.id").value(reportId))
                .andExpect(jsonPath("$.content[0].reporterName").value("Alice T."));

        mvc.perform(post("/api/admin/reports/{id}/remove", reportId).with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Advertising is not allowed\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/reports/{id}", reportId).with(as(alice))).andExpect(status().isNotFound());
        mvc.perform(get("/api/reports/{id}", reportId).with(as(bob)))
                .andExpect(jsonPath("$.status").value("REMOVED"))
                .andExpect(jsonPath("$.statusNote").value("Advertising is not allowed"));
        mvc.perform(get("/api/reports")).andExpect(jsonPath("$.totalElements").value(0));
        assertThat(jdbc.queryForObject("select status from report_flags", String.class)).isEqualTo("RESOLVED");
        assertThat(jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = 'MODERATION'",
                Long.class, bob.getId())).isEqualTo(1);

        mvc.perform(get("/api/admin/audit").with(as(admin)))
                .andExpect(jsonPath("$.content[0].action").value("REPORT_REMOVED"))
                .andExpect(jsonPath("$.content[0].actorName").value("Campus Moderator"));

        mvc.perform(post("/api/admin/reports/{id}/restore", reportId).with(as(admin)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/reports/{id}", reportId)).andExpect(status().isOk());
    }

    @Test
    void suspensionEndsActiveSessionsAndBlocksLogin() throws Exception {
        mvc.perform(post("/api/admin/users/{id}/suspend", bob.getId()).with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Fraudulent claims\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/me/dashboard").with(as(bob)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + bob.getEmail() + "\",\"password\":\"" + Fixtures.PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));

        mvc.perform(post("/api/admin/users/{id}/reinstate", bob.getId()).with(as(admin)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/me/dashboard").with(as(bob))).andExpect(status().isOk());
    }

    @Test
    void administratorsCannotBeSuspended() throws Exception {
        User otherAdmin = fixtures.admin("Second Moderator");
        mvc.perform(post("/api/admin/users/{id}/suspend", otherAdmin.getId()).with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"test\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void moderatorCanRevokeADisputedApproval() throws Exception {
        Long reportId = fixtures.found(bob, form("Laptop").category(Category.ELECTRONICS)).id();
        Long claimId = claimService.submit(reportId, new SubmitClaim("A sticker", null, null), principal(alice)).id();
        claimService.approve(claimId, null, principal(bob));

        mvc.perform(get("/api/admin/claims").param("status", "APPROVED").with(as(admin)))
                .andExpect(jsonPath("$.content[0].id").value(claimId));
        mvc.perform(get("/api/claims/{id}", claimId).with(as(admin)))
                .andExpect(jsonPath("$.viewerRole").value("MODERATOR"))
                .andExpect(jsonPath("$.actions.canApprove").value(false));
        mvc.perform(post("/api/admin/claims/{id}/revoke", claimId).with(as(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Owner disputed with receipt\"}"))
                .andExpect(jsonPath("$.status").value("REJECTED"));
        assertThat(jdbc.queryForObject("select status from reports where id = ?", String.class, reportId))
                .isEqualTo("ACTIVE");
    }

    @Test
    void statisticsAreComputedFromPersistedRecords() throws Exception {
        LocalDate day = LocalDate.now().minusDays(1);
        Long found = fixtures.found(bob, form("Keys").category(Category.KEYS).date(day)).id();
        fixtures.lost(alice, form("Umbrella").category(Category.OTHER).date(day));
        Long claimId = claimService.submit(found, new SubmitClaim("Red tag", null, null), principal(alice)).id();
        claimService.approve(claimId, null, principal(bob));
        claimService.confirmHandover(claimId, principal(bob));
        claimService.confirmHandover(claimId, principal(alice));

        mvc.perform(get("/api/admin/stats").with(as(admin)))
                .andExpect(jsonPath("$.users").value(3))
                .andExpect(jsonPath("$.lostReports").value(1))
                .andExpect(jsonPath("$.foundReports").value(1))
                .andExpect(jsonPath("$.activeFound").value(0))
                .andExpect(jsonPath("$.recoveries").value(1))
                .andExpect(jsonPath("$.weekly.length()").value(8))
                .andExpect(jsonPath("$.averageHoursToRecovery").isNumber());
        mvc.perform(get("/api/meta/stats"))
                .andExpect(jsonPath("$.activeLost").value(1))
                .andExpect(jsonPath("$.recoveries").value(1));
        mvc.perform(get("/api/me/history").with(as(alice)))
                .andExpect(jsonPath("$[0].role").value("OWNER"))
                .andExpect(jsonPath("$[0].otherPartyName").value("Bob M."));
        mvc.perform(get("/api/me/history").with(as(bob)))
                .andExpect(jsonPath("$[0].role").value("FINDER"));
    }

    @Test
    void dashboardSummarisesTheUsersOwnActivity() throws Exception {
        LocalDate day = LocalDate.now().minusDays(1);
        Long found = fixtures.found(bob, form("Black wallet").date(day)).id();
        fixtures.lost(alice, form("Black wallet").date(day));
        claimService.submit(found, new SubmitClaim("Initials inside", null, null), principal(alice));

        mvc.perform(get("/api/me/dashboard").with(as(alice)))
                .andExpect(jsonPath("$.activeLost").value(1))
                .andExpect(jsonPath("$.suggestedMatches").value(1))
                .andExpect(jsonPath("$.myPendingClaims").value(1))
                .andExpect(jsonPath("$.unreadNotifications").value(1));
        mvc.perform(get("/api/me/dashboard").with(as(bob)))
                .andExpect(jsonPath("$.activeFound").value(1))
                .andExpect(jsonPath("$.claimsToReview").value(1))
                .andExpect(jsonPath("$.activeReports[0].pendingClaims").value(1));
    }
}
