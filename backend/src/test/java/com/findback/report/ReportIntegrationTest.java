package com.findback.report;

import static com.findback.support.Fixtures.as;
import static com.findback.support.Fixtures.form;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.findback.support.IntegrationTest;
import com.findback.user.User;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;

class ReportIntegrationTest extends IntegrationTest {

    private static final String LOST_WALLET = """
            {"title":"Black leather wallet","category":"WALLETS","brand":"Woodland","color":"BLACK",
             "description":"Bi-fold wallet with a torn corner, contains a library card.",
             "locationCode":"LIBRARY","locationDetail":"Second floor reading area",
             "occurredDate":"%s","occurredTime":"15:30","privateNotes":"Has my initials A.M. inside"}
            """.formatted(LocalDate.now().minusDays(1));

    private User asha;
    private User ravi;

    @BeforeEach
    void users() {
        asha = fixtures.user("Asha Menon");
        ravi = fixtures.user("Ravi Kumar");
    }

    @Test
    void createLostReportPersistsAndShowsPrivateNotesOnlyToOwner() throws Exception {
        String body = mvc.perform(post("/api/reports/lost").with(as(asha)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(LOST_WALLET))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("LOST"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.location.name").value("Central Library"))
                .andExpect(jsonPath("$.privateNotes").value("Has my initials A.M. inside"))
                .andReturn().getResponse().getContentAsString();
        Long id = ((Number) com.jayway.jsonpath.JsonPath.read(body, "$.id")).longValue();

        assertThat(jdbc.queryForObject("select count(*) from reports where owner_id = ?", Long.class, asha.getId()))
                .isEqualTo(1);

        mvc.perform(get("/api/reports/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Black leather wallet"))
                .andExpect(jsonPath("$.reporterName").value("Asha M."))
                .andExpect(jsonPath("$.privateNotes").doesNotExist())
                .andExpect(jsonPath("$.viewerIsOwner").value(false));
        mvc.perform(get("/api/reports/{id}", id).with(as(ravi)))
                .andExpect(jsonPath("$.privateNotes").doesNotExist());
    }

    @Test
    void foundReportRequiresAVerificationQuestionThatAnonymousVisitorsCannotSee() throws Exception {
        mvc.perform(post("/api/reports/found").with(as(ravi)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(LOST_WALLET))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("QUESTION_REQUIRED"));

        Long id = fixtures.found(ravi, form("Brown wallet").question("What is written on the library card?")).id();
        mvc.perform(get("/api/reports/{id}", id))
                .andExpect(jsonPath("$.verificationQuestion").doesNotExist());
        mvc.perform(get("/api/reports/{id}", id).with(as(asha)))
                .andExpect(jsonPath("$.verificationQuestion").value("What is written on the library card?"));
    }

    @Test
    void publicFieldsRejectPhoneNumbersAndEmails() throws Exception {
        mvc.perform(post("/api/reports/lost").with(as(asha)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(LOST_WALLET.replace("contains a library card", "call me on 98470 12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SENSITIVE_DATA"));
        mvc.perform(post("/api/reports/lost").with(as(asha)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(LOST_WALLET.replace("Second floor reading area", "mail asha@example.edu")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SENSITIVE_DATA"));
    }

    @Test
    void validationErrorsAreReportedPerField() throws Exception {
        mvc.perform(post("/api/reports/lost").with(as(asha)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\",\"description\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(org.hamcrest.Matchers.hasItems(
                        "title", "description", "category", "locationCode", "occurredDate")));
    }

    @Test
    void onlyTheOwnerCanEditOrCloseAReport() throws Exception {
        Long id = fixtures.lost(asha, form("Blue umbrella").category(Category.OTHER)).id();
        mvc.perform(put("/api/reports/{id}", id).with(as(ravi)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(LOST_WALLET))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/reports/{id}/close", id).with(as(ravi)).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/reports/{id}/close", id).with(as(asha)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\":\"Found it in my bag\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
        mvc.perform(put("/api/reports/{id}", id).with(as(asha)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(LOST_WALLET))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_REPORT_STATUS"));
    }

    @Test
    void archivedReportsAreHiddenFromEveryoneButTheOwner() throws Exception {
        Long id = fixtures.lost(asha, form("Old notebook").category(Category.BOOKS)).id();
        mvc.perform(post("/api/reports/{id}/archive", id).with(as(asha)).with(csrf())).andExpect(status().isOk());
        mvc.perform(get("/api/reports/{id}", id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/reports/{id}", id).with(as(ravi))).andExpect(status().isNotFound());
        mvc.perform(get("/api/reports/{id}", id).with(as(asha))).andExpect(status().isOk());
    }

    @Test
    void writesRequireAuthentication() throws Exception {
        mvc.perform(post("/api/reports/lost").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(LOST_WALLET))
                .andExpect(status().isUnauthorized());
    }

    @Nested
    class Search {

        @BeforeEach
        void seed() {
            fixtures.lost(asha, form("Black leather wallet").description("Bi-fold wallet with student ID")
                    .location("LIBRARY").date(LocalDate.now().minusDays(2)));
            fixtures.lost(asha, form("Silver house keys").category(Category.KEYS)
                    .description("Three keys on a red lanyard").location("CANTEEN").date(LocalDate.now().minusDays(5)));
            fixtures.found(ravi, form("Brown wallet found").description("Leather wallet near the canteen")
                    .location("CANTEEN").date(LocalDate.now().minusDays(1)));
            fixtures.lost(ravi, form("Wireless earbuds").category(Category.ELECTRONICS)
                    .description("White earbuds in a charging case").location("LAB_COMPLEX")
                    .date(LocalDate.now().minusDays(20)));
            Long closed = fixtures.lost(ravi, form("Closed wallet report").description("Wallet that was recovered")).id();
            jdbc.update("update reports set status = 'CLOSED' where id = ?", closed);
        }

        @Test
        void filtersByTypeAndExcludesInactiveReports() throws Exception {
            mvc.perform(get("/api/reports").param("type", "LOST"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(3))
                    .andExpect(jsonPath("$.content[*].title").value(org.hamcrest.Matchers.not(
                            org.hamcrest.Matchers.hasItem("Closed wallet report"))));
        }

        @Test
        void keywordSearchMatchesPrefixesAndStems() throws Exception {
            mvc.perform(get("/api/reports").param("q", "wall"))
                    .andExpect(jsonPath("$.totalElements").value(2));
            mvc.perform(get("/api/reports").param("q", "wallets").param("type", "FOUND"))
                    .andExpect(jsonPath("$.content[*].title").value(contains("Brown wallet found")));
            mvc.perform(get("/api/reports").param("q", "lanyard"))
                    .andExpect(jsonPath("$.content[*].title").value(contains("Silver house keys")));
        }

        @Test
        void operatorCharactersInQueriesAreNeutralised() throws Exception {
            mvc.perform(get("/api/reports").param("q", "wallet & | ! :* ( ' ;"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(2));
        }

        @Test
        void filtersByCategoryLocationAndDateRange() throws Exception {
            mvc.perform(get("/api/reports").param("category", "KEYS", "ELECTRONICS"))
                    .andExpect(jsonPath("$.totalElements").value(2));
            mvc.perform(get("/api/reports").param("location", "CANTEEN"))
                    .andExpect(jsonPath("$.totalElements").value(2));
            mvc.perform(get("/api/reports").param("from", LocalDate.now().minusDays(6).toString())
                            .param("to", LocalDate.now().minusDays(2).toString()))
                    .andExpect(jsonPath("$.content[*].title").value(org.hamcrest.Matchers.containsInAnyOrder(
                            "Black leather wallet", "Silver house keys")));
        }

        @Test
        void paginatesAndSortsDeterministically() throws Exception {
            mvc.perform(get("/api/reports").param("size", "2").param("page", "0").param("sort", "RECENTLY_OCCURRED"))
                    .andExpect(jsonPath("$.totalElements").value(4))
                    .andExpect(jsonPath("$.totalPages").value(2))
                    .andExpect(jsonPath("$.content[*].title").value(contains("Brown wallet found", "Black leather wallet")));
            mvc.perform(get("/api/reports").param("size", "2").param("page", "1").param("sort", "RECENTLY_OCCURRED"))
                    .andExpect(jsonPath("$.content[*].title").value(contains("Silver house keys", "Wireless earbuds")));
        }

        @Test
        void rejectsOversizedPages() throws Exception {
            mvc.perform(get("/api/reports").param("size", "500")).andExpect(status().isBadRequest());
        }

        @Test
        void broadSearchesStopCountingAtTheCapButNarrowOnesAreExact() throws Exception {
            jdbc.update("""
                    INSERT INTO reports (owner_id, type, title, category, description, location_code, occurred_at)
                    SELECT ?, 'FOUND', 'Bulk umbrella ' || g, 'OTHER', 'Plain umbrella number ' || g, 'CANTEEN',
                           now() - make_interval(mins => g)
                      FROM generate_series(1, 1005) g""", ravi.getId());
            mvc.perform(get("/api/reports").param("type", "FOUND"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(ReportSearchRepository.COUNT_CAP))
                    .andExpect(jsonPath("$.totalIsLowerBound").value(true))
                    .andExpect(jsonPath("$.content.length()").value(12));
            mvc.perform(get("/api/reports").param("q", "wallet"))
                    .andExpect(jsonPath("$.totalElements").value(2))
                    .andExpect(jsonPath("$.totalIsLowerBound").value(false));
        }
    }

    @Nested
    class Photos {

        @Test
        void uploadReencodesImageAndServesIt() throws Exception {
            Long id = fixtures.lost(asha, form("Red water bottle").category(Category.OTHER)).id();
            MockMultipartFile file = new MockMultipartFile("file", "bottle.png", "image/png", png(2400, 1200));
            mvc.perform(multipart("/api/reports/{id}/photo", id).file(file).with(as(asha)).with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.photoUrl").isNotEmpty());

            byte[] served = mvc.perform(get("/api/reports/{id}/photo", id))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                    .andReturn().getResponse().getContentAsByteArray();
            BufferedImage image = ImageIO.read(new java.io.ByteArrayInputStream(served));
            assertThat(image.getWidth()).isEqualTo(1600);
            assertThat(image.getHeight()).isEqualTo(800);
        }

        @Test
        void rejectsFilesThatAreNotRealImages() throws Exception {
            Long id = fixtures.lost(asha, form("Red water bottle").category(Category.OTHER)).id();
            MockMultipartFile fake = new MockMultipartFile("file", "photo.jpg", "image/jpeg",
                    "<script>alert(1)</script>".getBytes());
            mvc.perform(multipart("/api/reports/{id}/photo", id).file(fake).with(as(asha)).with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE"));
        }

        @Test
        void photosFollowTheReportsVisibility() throws Exception {
            Long id = fixtures.lost(asha, form("Red water bottle").category(Category.OTHER)).id();
            MockMultipartFile file = new MockMultipartFile("file", "b.png", "image/png", png(40, 40));
            mvc.perform(multipart("/api/reports/{id}/photo", id).file(file).with(as(asha)).with(csrf()))
                    .andExpect(status().isOk());
            mvc.perform(get("/api/reports/{id}/photo", id)).andExpect(status().isOk());

            mvc.perform(post("/api/reports/{id}/archive", id).with(as(asha)).with(csrf())).andExpect(status().isOk());
            mvc.perform(get("/api/reports/{id}/photo", id)).andExpect(status().isNotFound());
            mvc.perform(get("/api/reports/{id}/photo", id).with(as(ravi))).andExpect(status().isNotFound());
            mvc.perform(get("/api/reports/{id}/photo", id).with(as(asha))).andExpect(status().isOk());
        }

        @Test
        void onlyOwnerCanUpload() throws Exception {
            Long id = fixtures.lost(asha, form("Red water bottle").category(Category.OTHER)).id();
            MockMultipartFile file = new MockMultipartFile("file", "b.png", "image/png", png(10, 10));
            mvc.perform(multipart("/api/reports/{id}/photo", id).file(file).with(as(ravi)).with(csrf()))
                    .andExpect(status().isForbidden());
        }

        private static byte[] png(int width, int height) throws Exception {
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        }
    }
}
