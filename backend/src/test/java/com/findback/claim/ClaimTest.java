package com.findback.claim;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.findback.common.ApiException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** State-machine rules of a claim, independent of persistence. */
class ClaimTest {

    private static final Instant NOW = Instant.parse("2026-11-01T10:00:00Z");

    private static Claim pending() {
        return new Claim(null, null, null, "A red sticker", null);
    }

    @Test
    void pendingClaimCanBeApprovedRejectedOrWithdrawn() {
        Claim a = pending();
        a.approve("Matches", NOW);
        assertThat(a.getStatus()).isEqualTo(ClaimStatus.APPROVED);

        Claim r = pending();
        r.reject("Wrong sticker", NOW);
        assertThat(r.getStatus()).isEqualTo(ClaimStatus.REJECTED);

        Claim w = pending();
        w.withdraw(NOW);
        assertThat(w.getStatus()).isEqualTo(ClaimStatus.WITHDRAWN);
    }

    @Test
    void terminalStatesCannotTransition() {
        Claim rejected = pending();
        rejected.reject(null, NOW);
        assertThatThrownBy(() -> rejected.approve(null, NOW)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> rejected.withdraw(NOW)).isInstanceOf(ApiException.class);

        Claim withdrawn = pending();
        withdrawn.withdraw(NOW);
        assertThatThrownBy(() -> withdrawn.reject(null, NOW)).isInstanceOf(ApiException.class);
    }

    @Test
    void approvedClaimCannotBeApprovedOrRejectedAgain() {
        Claim claim = pending();
        claim.approve(null, NOW);
        assertThatThrownBy(() -> claim.approve(null, NOW))
                .isInstanceOf(ApiException.class).hasMessageContaining("pending");
        assertThatThrownBy(() -> claim.reject(null, NOW)).isInstanceOf(ApiException.class);
    }

    @Test
    void handoverCompletesOnlyWhenBothPartiesConfirm() {
        Claim claim = pending();
        claim.approve(null, NOW);
        assertThat(claim.confirmHandover(Claim.Party.FINDER, NOW)).isFalse();
        assertThat(claim.confirmHandover(Claim.Party.FINDER, NOW.plusSeconds(5))).isFalse(); // idempotent
        assertThat(claim.getFinderConfirmedAt()).isEqualTo(NOW);
        assertThat(claim.confirmHandover(Claim.Party.CLAIMANT, NOW.plusSeconds(60))).isTrue();
        assertThat(claim.getCompletedAt()).isEqualTo(NOW.plusSeconds(60));
        assertThat(claim.isOpen()).isFalse();
        assertThatThrownBy(() -> claim.withdraw(NOW)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> claim.confirmHandover(Claim.Party.CLAIMANT, NOW)).isInstanceOf(ApiException.class);
    }

    @Test
    void handoverRequiresApproval() {
        assertThatThrownBy(() -> pending().confirmHandover(Claim.Party.FINDER, NOW))
                .isInstanceOf(ApiException.class).hasMessageContaining("approved");
    }

    @Test
    void approvedClaimCanBeWithdrawnOrRevokedBeforeCompletion() {
        Claim withdrawn = pending();
        withdrawn.approve(null, NOW);
        withdrawn.withdraw(NOW);
        assertThat(withdrawn.getStatus()).isEqualTo(ClaimStatus.WITHDRAWN);

        Claim revoked = pending();
        revoked.approve(null, NOW);
        revoked.confirmHandover(Claim.Party.FINDER, NOW);
        revoked.revoke("Dispute: wrong person", NOW);
        assertThat(revoked.getStatus()).isEqualTo(ClaimStatus.REJECTED);
        assertThat(revoked.getFinderConfirmedAt()).isNull();
    }
}
