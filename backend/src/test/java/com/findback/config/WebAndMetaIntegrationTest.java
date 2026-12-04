package com.findback.config;

import static com.findback.support.Fixtures.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.findback.support.IntegrationTest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

class WebAndMetaIntegrationTest extends IntegrationTest {

    @ParameterizedTest
    @ValueSource(strings = {"/browse", "/items/42", "/claims/7", "/admin"})
    void clientRoutesServeTheSinglePageApp(String path) throws Exception {
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("TEST-SPA")))
                .andExpect(header().string("Cache-Control", "no-cache"))
                .andExpect(header().exists("Content-Security-Policy"));
    }

    @Test
    void rootForwardsToTheAppShell() throws Exception {
        // Spring Boot's welcome-page mapping forwards "/" to index.html (a real container then renders it).
        var result = mvc.perform(get("/")).andExpect(status().isOk()).andReturn();
        assertThat(result.getResponse().getContentAsString() + result.getResponse().getForwardedUrl())
                .containsAnyOf("TEST-SPA", "index.html");
    }

    @Test
    void hashedAssetsAreCachedForAYear() throws Exception {
        mvc.perform(get("/assets/app-123.js"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("max-age=31536000")));
    }

    @Test
    void missingFilesAndUnknownApiPathsDoNotFallBackToHtml() throws Exception {
        mvc.perform(get("/assets/missing.js")).andExpect(status().isNotFound());
        mvc.perform(get("/favicon-missing.png")).andExpect(status().isNotFound());
        mvc.perform(get("/api/does-not-exist").with(as(fixtures.user("Api Prober"))))
                .andExpect(status().isNotFound())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("TEST-SPA"))));
    }

    @Test
    void clientConfigIsPublic() throws Exception {
        mvc.perform(get("/api/meta/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.demoReadOnly").value(false))
                .andExpect(jsonPath("$.demoAccounts").value(false));
    }

    @Test
    void invalidCsrfTokenIsReportedWithADistinctCode() throws Exception {
        var result = mvc.perform(post("/api/auth/login")
                        .cookie(new Cookie("XSRF-TOKEN", "stale-token"))
                        .header("X-XSRF-TOKEN", "different-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@b.c\",\"password\":\"whatever1\"}"))
                .andExpect(status().isForbidden())
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).contains("CSRF_INVALID");
    }
}
