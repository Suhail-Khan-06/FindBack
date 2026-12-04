package com.findback.claim;

import static com.findback.support.Fixtures.form;
import static com.findback.support.Fixtures.principal;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;

import com.findback.claim.ClaimDtos.SubmitClaim;
import com.findback.notification.NotificationService;
import com.findback.notification.NotificationType;
import com.findback.support.IntegrationTest;
import com.findback.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** A failure late in the approval transaction must leave no partial state behind. */
class ClaimRollbackTest extends IntegrationTest {

    @Autowired
    private ClaimService claimService;

    @MockitoSpyBean
    private NotificationService notificationService;

    @Test
    void approvalIsAtomic() {
        User finder = fixtures.user("Ravi Kumar");
        Long reportId = fixtures.found(finder, form("Wallet")).id();
        Long claimId = claimService.submit(reportId, new SubmitClaim("red sticker", null, null),
                principal(fixtures.user("Asha Menon"))).id();
        doThrow(new IllegalStateException("simulated failure")).when(notificationService)
                .notify(anyLong(), eq(NotificationType.CLAIM_APPROVED), anyString(), anyString(), any());

        assertThatThrownBy(() -> claimService.approve(claimId, null, principal(finder)))
                .isInstanceOf(IllegalStateException.class);

        assertThat(jdbc.queryForObject("select status from claims where id = ?", String.class, claimId))
                .isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("select status from reports where id = ?", String.class, reportId))
                .isEqualTo("ACTIVE");
    }
}
