package com.findback.matching;

import static com.findback.support.Fixtures.as;
import static com.findback.support.Fixtures.form;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.findback.report.Category;
import com.findback.report.ItemColor;
import com.findback.support.IntegrationTest;
import com.findback.user.User;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class MatchingIntegrationTest extends IntegrationTest {

    private User owner;
    private User finder;
    private User otherFinder;

    @BeforeEach
    void users() {
        owner = fixtures.user("Asha Menon");
        finder = fixtures.user("Ravi Kumar");
        otherFinder = fixtures.user("Neha Joseph");
    }

    @Test
    void lostReportReceivesRankedExplainedMatches() throws Exception {
        LocalDate day = LocalDate.now().minusDays(2);
        Long correct = fixtures.found(finder, form("Black wallet found").color(ItemColor.BLACK).brand("Woodland")
                .description("Leather bi-fold wallet with a library card, found on a reading table")
                .location("LIBRARY").date(day)).id();
        Long distractor = fixtures.found(otherFinder, form("Brown purse").color(ItemColor.BROWN)
                .description("Small brown purse with coins").location("HOSTEL_1").date(day.plusDays(1))).id();
        Long lostId = fixtures.lost(owner, form("Black leather wallet").color(ItemColor.BLACK).brand("Woodland")
                .description("Bi-fold leather wallet, has my library card and some cash").location("LIBRARY")
                .date(day)).id();

        mvc.perform(get("/api/reports/{id}/matches", lostId).with(as(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].report.id").value(correct))
                .andExpect(jsonPath("$[0].tier").value("STRONG"))
                .andExpect(jsonPath("$[0].summary").value(startsWith("Strong potential match")))
                .andExpect(jsonPath("$[0].matching").value(hasItem("Same location (Central Library)")))
                .andExpect(jsonPath("$[0].components.text").isNumber())
                .andExpect(jsonPath("$[?(@.report.id == " + distractor + ")]").isEmpty());
    }

    @Test
    void newMatchesNotifyBothOwnersExactlyOnce() throws Exception {
        LocalDate day = LocalDate.now().minusDays(1);
        Long foundId = fixtures.found(finder, form("Silver keys").category(Category.KEYS).color(ItemColor.SILVER)
                .description("Bunch of three keys with a blue bottle-opener keychain").location("CANTEEN")
                .date(day)).id();
        Long lostId = fixtures.lost(owner, form("House keys").category(Category.KEYS).color(ItemColor.SILVER)
                .description("Three keys on a blue keychain shaped like a bottle opener").location("CANTEEN")
                .date(day)).id();

        assertThat(jdbc.queryForObject("select count(*) from match_suggestions where lost_report_id = ? and found_report_id = ?",
                Long.class, lostId, foundId)).isEqualTo(1);
        assertThat(countNotifications(owner)).isEqualTo(1);
        assertThat(countNotifications(finder)).isEqualTo(1);

        // Re-saving the lost report must not notify again.
        mvc.perform(put("/api/reports/{id}", lostId).with(as(owner)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"House keys","category":"KEYS","color":"SILVER","locationCode":"CANTEEN",
                                 "description":"Three keys on a blue keychain shaped like a bottle opener (updated)",
                                 "occurredDate":"%s","occurredTime":"14:00"}""".formatted(day)))
                .andExpect(status().isOk());
        assertThat(countNotifications(owner)).isEqualTo(1);

        mvc.perform(get("/api/notifications").with(as(owner)))
                .andExpect(jsonPath("$.content[0].type").value("MATCH_FOUND"))
                .andExpect(jsonPath("$.content[0].link").value("/items/" + lostId + "/matches"));
        mvc.perform(get("/api/notifications/unread-count").with(as(finder)))
                .andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void ownReportsAreNeverMatchedWithEachOther() throws Exception {
        LocalDate day = LocalDate.now().minusDays(1);
        fixtures.found(owner, form("Black wallet").date(day));
        Long lostId = fixtures.lost(owner, form("Black wallet").date(day)).id();
        mvc.perform(get("/api/reports/{id}/matches", lostId).with(as(owner)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void matchesAreVisibleOnlyToTheReportOwner() throws Exception {
        Long lostId = fixtures.lost(owner, form("Black wallet")).id();
        mvc.perform(get("/api/reports/{id}/matches", lostId).with(as(finder))).andExpect(status().isForbidden());
        mvc.perform(get("/api/reports/{id}/matches", lostId)).andExpect(status().isUnauthorized());
    }

    @Test
    void closedReportsHaveNoSuggestions() throws Exception {
        LocalDate day = LocalDate.now().minusDays(1);
        fixtures.found(finder, form("Black wallet").date(day));
        Long lostId = fixtures.lost(owner, form("Black wallet").date(day)).id();
        mvc.perform(post("/api/reports/{id}/close", lostId).with(as(owner)).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/reports/{id}/matches", lostId).with(as(owner)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void notificationsCanBeMarkedReadOnlyByTheirRecipient() throws Exception {
        LocalDate day = LocalDate.now().minusDays(1);
        fixtures.found(finder, form("Black wallet").date(day));
        fixtures.lost(owner, form("Black wallet").date(day));
        Long id = jdbc.queryForObject("select id from notifications where user_id = ?", Long.class, owner.getId());
        mvc.perform(post("/api/notifications/{id}/read", id).with(as(finder)).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/notifications/{id}/read", id).with(as(owner)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/notifications/unread-count").with(as(owner))).andExpect(jsonPath("$.count").value(0));
    }

    private long countNotifications(User user) {
        return jdbc.queryForObject("select count(*) from notifications where user_id = ?", Long.class, user.getId());
    }
}
