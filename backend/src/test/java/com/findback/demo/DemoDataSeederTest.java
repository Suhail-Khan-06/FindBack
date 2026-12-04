package com.findback.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.findback.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** The demo seed runs through the real services and produces every documented scenario. */
@TestPropertySource(properties = "findback.demo.seed=true")
class DemoDataSeederTest extends IntegrationTest {

    @Autowired
    private DemoDataSeeder seeder;

    @Test
    void seedsAllDemoScenarios() {
        seeder.seed();
        assertThat(count("select count(*) from users")).isEqualTo(9);
        assertThat(count("select count(*) from users where role = 'ADMIN'")).isEqualTo(1);
        assertThat(count("select count(*) from reports where status = 'RETURNED'")).isEqualTo(2);
        assertThat(count("select count(*) from claims where status = 'REJECTED'")).isEqualTo(1);
        assertThat(count("select count(*) from claims where status = 'PENDING'")).isEqualTo(1);
        assertThat(count("select count(*) from claims where status = 'APPROVED' and completed_at is null")).isEqualTo(1);
        assertThat(count("select count(*) from report_flags where status = 'OPEN'")).isEqualTo(2);
        assertThat(count("select count(*) from match_suggestions")).isGreaterThanOrEqualTo(4);
        assertThat(count("select count(*) from reports where created_at > now()")).isZero();
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
