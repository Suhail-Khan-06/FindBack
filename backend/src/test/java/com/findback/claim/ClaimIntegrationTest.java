package com.findback.claim;

import static com.findback.support.Fixtures.as;
import static com.findback.support.Fixtures.form;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.findback.report.Category;
import com.findback.support.IntegrationTest;
import com.findback.user.User;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class ClaimIntegrationTest extends IntegrationTest {

    private User finder;
    private User owner;
    private User impostor;
    private User stranger;
    private Long foundId;
    private Long lostId;

    @BeforeEach
    void setUp() {
        finder = fixtures.user("Ravi Kumar");
        owner = fixtures.user("Asha Menon");
        impostor = fixtures.user("Karan Shah");
        stranger = fixtures.user("Neha Joseph");
        foundId = fixtures.found(finder, form("Silver keys").category(Category.KEYS)
                .question("What is attached to the key ring?").privateNotes("Blue bottle-opener keychain")).id();
        lostId = fixtures.lost(owner, form("House keys").category(Category.KEYS)).id();
    }

    @Test
    void fullRecoveryWorkflow() throws Exception {
        Long claimId = submit(owner, "A blue bottle opener", lostId).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.viewerRole").value("CLAIMANT"))
                .andReturn().getResponse().getContentAsString().transform(this::id);
        assertThat(notifications(finder, "CLAIM_RECEIVED")).isEqualTo(1);

        mvc.perform(get("/api/claims/{id}", claimId).with(as(finder)))
                .andExpect(jsonPath("$.verificationAnswer").value("A blue bottle opener"))
                .andExpect(jsonPath("$.actions.canApprove").value(true));

        mvc.perform(post("/api/claims/{id}/approve", claimId).with(as(finder)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.collectionPoints[0].name").value("Main Gate & Security Desk"));
        assertThat(reportStatus(foundId)).isEqualTo("HANDOVER_PENDING");
        assertThat(notifications(owner, "CLAIM_APPROVED")).isEqualTo(1);

        // One confirmation is not enough.
        mvc.perform(post("/api/claims/{id}/confirm-handover", claimId).with(as(finder)).with(csrf()))
                .andExpect(jsonPath("$.handover.finderConfirmed").value(true))
                .andExpect(jsonPath("$.handover.completedAt").doesNotExist());
        assertThat(reportStatus(foundId)).isEqualTo("HANDOVER_PENDING");

        mvc.perform(post("/api/claims/{id}/confirm-handover", claimId).with(as(owner)).with(csrf()))
                .andExpect(jsonPath("$.handover.completedAt").exists());
        assertThat(reportStatus(foundId)).isEqualTo("RETURNED");
        assertThat(reportStatus(lostId)).isEqualTo("RETURNED");
        assertThat(notifications(owner, "ITEM_RETURNED")).isEqualTo(1);
        assertThat(notifications(finder, "ITEM_RETURNED")).isEqualTo(1);
    }

    @Test
    void returningTheItemClosesCompetingClaims() throws Exception {
        Long genuine = id(submit(owner, "Blue bottle opener", null).andReturn().getResponse().getContentAsString());
        Long wrong = id(submit(impostor, "A red tag", null).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/claims/{id}/reject", wrong).with(as(finder)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"The answer does not match\"}"))
                .andExpect(jsonPath("$.status").value("REJECTED"));
        Long third = id(submit(stranger, "No idea, maybe a ring", null).andReturn().getResponse().getContentAsString());

        mvc.perform(post("/api/claims/{id}/approve", genuine).with(as(finder)).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/claims/{id}/confirm-handover", genuine).with(as(finder)).with(csrf()));
        mvc.perform(post("/api/claims/{id}/confirm-handover", genuine).with(as(owner)).with(csrf()));

        assertThat(claimStatus(third)).isEqualTo("REJECTED");
        assertThat(notifications(impostor, "CLAIM_REJECTED")).isEqualTo(1);
    }

    @Test
    void secondApprovalForTheSameItemIsRejected() throws Exception {
        Long first = id(submit(owner, "Blue bottle opener", null).andReturn().getResponse().getContentAsString());
        Long second = id(submit(impostor, "Blue opener", null).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/claims/{id}/approve", first).with(as(finder)).with(csrf())).andExpect(status().isOk());
        mvc.perform(post("/api/claims/{id}/approve", second).with(as(finder)).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_APPROVED"));
        // New claims are not accepted while a handover is pending.
        submit(stranger, "Opener", null).andExpect(status().isConflict());
    }

    @Test
    void duplicateOpenClaimsAreRejected() throws Exception {
        submit(owner, "Blue bottle opener", null).andExpect(status().isCreated());
        submit(owner, "Blue bottle opener again", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_CLAIM"));
    }

    @Test
    void findersCannotClaimTheirOwnItemsAndLostReportsCannotBeClaimed() throws Exception {
        submit(finder, "Mine", null).andExpect(status().isForbidden());
        mvc.perform(post("/api/reports/{id}/claims", lostId).with(as(impostor)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"verificationAnswer\":\"anything\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOT_CLAIMABLE"));
    }

    @Test
    void claimantsCannotLinkSomeoneElsesLostReport() throws Exception {
        submit(impostor, "Blue opener", lostId)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LOST_REPORT"));
    }

    @Test
    void claimDetailsAndAnswersArePrivateToTheParties() throws Exception {
        Long claimId = id(submit(owner, "Blue bottle opener", null).andReturn().getResponse().getContentAsString());
        mvc.perform(get("/api/claims/{id}", claimId).with(as(stranger))).andExpect(status().isNotFound());
        mvc.perform(get("/api/claims/{id}", claimId)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/reports/{id}/claims", foundId).with(as(stranger))).andExpect(status().isForbidden());
        mvc.perform(get("/api/claims/{id}/messages", claimId).with(as(stranger))).andExpect(status().isNotFound());
        // The finder's private notes never leak through the public report or the claim.
        mvc.perform(get("/api/reports/{id}", foundId).with(as(owner)))
                .andExpect(jsonPath("$.privateNotes").doesNotExist());
    }

    @Test
    void onlyTheFinderDecidesAndOnlyTheClaimantWithdraws() throws Exception {
        Long claimId = id(submit(owner, "Blue bottle opener", null).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/claims/{id}/approve", claimId).with(as(owner)).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/claims/{id}/approve", claimId).with(as(stranger)).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/claims/{id}/withdraw", claimId).with(as(finder)).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/claims/{id}/withdraw", claimId).with(as(owner)).with(csrf()))
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));
    }

    @Test
    void withdrawingAnApprovedClaimReopensTheItem() throws Exception {
        Long claimId = id(submit(owner, "Blue bottle opener", null).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/claims/{id}/approve", claimId).with(as(finder)).with(csrf()));
        mvc.perform(post("/api/claims/{id}/withdraw", claimId).with(as(owner)).with(csrf())).andExpect(status().isOk());
        assertThat(reportStatus(foundId)).isEqualTo("ACTIVE");
    }

    @Test
    void conversationIsLimitedToTheTwoParties() throws Exception {
        Long claimId = id(submit(owner, "Blue bottle opener", null).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/claims/{id}/messages", claimId).with(as(finder)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"Can you describe the keychain colour?\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/claims/{id}/messages", claimId).with(as(stranger)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"hi\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/claims/{id}/messages", claimId).with(as(owner)))
                .andExpect(jsonPath("$[0].body").value("Can you describe the keychain colour?"))
                .andExpect(jsonPath("$[0].mine").value(false))
                .andExpect(jsonPath("$[0].senderName").value("Ravi K."));
        mvc.perform(get("/api/conversations").with(as(owner)))
                .andExpect(jsonPath("$.content[0].claimId").value(claimId))
                .andExpect(jsonPath("$.content[0].otherPartyName").value("Ravi K."))
                .andExpect(jsonPath("$.content[0].lastMessage").value("Can you describe the keychain colour?"));
        assertThat(notifications(owner, "NEW_MESSAGE")).isEqualTo(1);

        mvc.perform(post("/api/claims/{id}/withdraw", claimId).with(as(owner)).with(csrf()));
        mvc.perform(post("/api/claims/{id}/messages", claimId).with(as(owner)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"bye\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONVERSATION_CLOSED"));
    }

    @Test
    void claimSubmissionsAreRateLimitedPerDay() throws Exception {
        for (int i = 0; i < ClaimService.MAX_CLAIMS_PER_DAY; i++) {
            Long item = fixtures.found(finder, form("Item " + i).category(Category.OTHER)).id();
            mvc.perform(post("/api/reports/{id}/claims", item).with(as(impostor)).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"verificationAnswer\":\"guess\"}"))
                    .andExpect(status().isCreated());
        }
        submit(impostor, "guess", null).andExpect(status().isTooManyRequests());
    }

    private ResultActions submit(User claimant, String answer, Long lostReportId) throws Exception {
        String body = lostReportId == null
                ? "{\"verificationAnswer\":\"" + answer + "\"}"
                : "{\"verificationAnswer\":\"" + answer + "\",\"lostReportId\":" + lostReportId + "}";
        return mvc.perform(post("/api/reports/{id}/claims", foundId).with(as(claimant)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private Long id(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private String reportStatus(Long id) {
        return jdbc.queryForObject("select status from reports where id = ?", String.class, id);
    }

    private String claimStatus(Long id) {
        return jdbc.queryForObject("select status from claims where id = ?", String.class, id);
    }

    private long notifications(User user, String type) {
        return jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = ?", Long.class,
                user.getId(), type);
    }
}
