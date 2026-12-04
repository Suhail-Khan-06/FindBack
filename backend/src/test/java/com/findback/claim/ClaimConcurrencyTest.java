package com.findback.claim;

import static com.findback.support.Fixtures.form;
import static com.findback.support.Fixtures.principal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.findback.auth.UserPrincipal;
import com.findback.claim.ClaimDtos.SubmitClaim;
import com.findback.common.ApiException;
import com.findback.report.Category;
import com.findback.support.IntegrationTest;
import com.findback.user.User;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/** Concurrency guarantees of claim approval, exercised against real PostgreSQL row locks and indexes. */
class ClaimConcurrencyTest extends IntegrationTest {

    private static final int ROUNDS = 10;
    private static final int CONCURRENT_APPROVALS = 4;

    @Autowired
    private ClaimService claimService;

    @Test
    void simultaneousApprovalsOfDifferentClaimsApproveExactlyOne() throws Exception {
        User finder = fixtures.user("Ravi Kumar");
        UserPrincipal finderPrincipal = principal(finder);
        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_APPROVALS);
        try {
            for (int round = 0; round < ROUNDS; round++) {
                Long reportId = fixtures.found(finder, form("Laptop " + round).category(Category.ELECTRONICS)).id();
                List<Long> claimIds = new ArrayList<>();
                for (int i = 0; i < CONCURRENT_APPROVALS; i++) {
                    User claimant = fixtures.user("Claimant " + round + " " + i);
                    claimIds.add(claimService.submit(reportId, new SubmitClaim("sticker " + i, null, null),
                            principal(claimant)).id());
                }
                CyclicBarrier start = new CyclicBarrier(CONCURRENT_APPROVALS);
                List<Future<Boolean>> outcomes = new ArrayList<>();
                for (Long claimId : claimIds) {
                    outcomes.add(pool.submit(() -> {
                        start.await(10, TimeUnit.SECONDS);
                        try {
                            claimService.approve(claimId, null, finderPrincipal);
                            return true;
                        } catch (ApiException e) {
                            assertThat(e.getCode()).isEqualTo("ALREADY_APPROVED");
                            return false;
                        }
                    }));
                }
                long successes = 0;
                for (Future<Boolean> outcome : outcomes) {
                    successes += outcome.get(30, TimeUnit.SECONDS) ? 1 : 0;
                }
                assertThat(successes).as("round %d", round).isEqualTo(1);
                assertThat(jdbc.queryForObject("select count(*) from claims where report_id = ? and status = 'APPROVED'",
                        Long.class, reportId)).isEqualTo(1);
                assertThat(jdbc.queryForObject("select status from reports where id = ?", String.class, reportId))
                        .isEqualTo("HANDOVER_PENDING");
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void databaseRejectsASecondApprovedClaimEvenIfApplicationChecksAreBypassed() {
        User finder = fixtures.user("Ravi Kumar");
        Long reportId = fixtures.found(finder, form("Phone").category(Category.ELECTRONICS)).id();
        Long a = claimService.submit(reportId, new SubmitClaim("a", null, null), principal(fixtures.user("Ann Lee"))).id();
        Long b = claimService.submit(reportId, new SubmitClaim("b", null, null), principal(fixtures.user("Bob Ray"))).id();
        jdbc.update("update claims set status = 'APPROVED' where id = ?", a);
        assertThatThrownBy(() -> jdbc.update("update claims set status = 'APPROVED' where id = ?", b))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ux_claims_one_approved_per_report");
    }

    @Test
    void databaseRejectsDuplicateOpenClaimsFromTheSamePerson() {
        User finder = fixtures.user("Ravi Kumar");
        User claimant = fixtures.user("Asha Menon");
        Long reportId = fixtures.found(finder, form("Wallet")).id();
        claimService.submit(reportId, new SubmitClaim("a", null, null), principal(claimant));
        assertThatThrownBy(() -> jdbc.update("""
                insert into claims (report_id, claimant_id, verification_answer) values (?, ?, 'again')""",
                reportId, claimant.getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ux_claims_one_open_per_claimant");
    }
}
