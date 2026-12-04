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
        // The completed key recovery is replayed as happening a day after the keys were handed in.
        assertThat(count("""
                select round(extract(epoch from c.completed_at - r.created_at) / 3600)
                  from claims c join reports r on r.id = c.report_id where c.completed_at is not null""")).isEqualTo(26);
        assertThat(count("select count(*) from claim_messages m join claims c on c.id = m.claim_id"
                + " where c.completed_at is not null and m.created_at > c.completed_at")).isZero();
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
