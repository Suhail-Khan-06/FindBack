package com.findback.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Base class for full-stack integration tests against a real PostgreSQL database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(Fixtures.class)
public abstract class IntegrationTest {

    /** Every table holding user-generated data; reference data (campus locations) is kept. */
    private static final String USER_DATA_TABLES = "users, reports, stored_images, notifications, match_suggestions, claims, claim_messages, report_flags, audit_events";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    private com.findback.auth.AuthRateLimits rateLimits;

    @Autowired
    protected Fixtures fixtures;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        TestDatabase.Connection db = TestDatabase.get();
        registry.add("spring.datasource.url", db::url);
        registry.add("spring.datasource.username", db::username);
        registry.add("spring.datasource.password", db::password);
    }

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("TRUNCATE " + USER_DATA_TABLES + " RESTART IDENTITY CASCADE");
        rateLimits.reset();
    }
}
