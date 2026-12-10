package dev.obrenoxs.ticketing.auth.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.auth.api.OrganizerApprovals;
import dev.obrenoxs.ticketing.auth.internal.domain.Role;
import dev.obrenoxs.ticketing.auth.internal.error.AuthErrorCode;
import dev.obrenoxs.ticketing.auth.internal.repository.AccountRepository;
import dev.obrenoxs.ticketing.auth.internal.repository.OrganizerProfileRepository;
import dev.obrenoxs.ticketing.auth.internal.service.OrganizerApprovalService;
import dev.obrenoxs.ticketing.platform.api.error.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class OrganizerApprovalsIntegrationTest extends AbstractIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-11-20T12:00:00Z");

    @Autowired
    OrganizerApprovals approvals;

    @Autowired
    OrganizerApprovalService decisions;

    @Autowired
    AccountRepository accounts;

    @Autowired
    OrganizerProfileRepository profiles;

    private AuthTestData data;

    @BeforeEach
    void setUpData() {
        data = new AuthTestData(accounts, profiles);
    }

    @Test
    void shouldNotApproveWhilePending() {
        UUID organizer = data.pendingOrganizer();

        assertThat(approvals.isApproved(organizer)).isFalse();
        assertThatThrownBy(() -> approvals.requireApproved(organizer))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.ORGANIZER_NOT_APPROVED));
    }

    @Test
    void shouldReflectTheDecisionImmediately() {
        UUID organizer = data.pendingOrganizer();
        UUID admin = data.account(Role.BUYER);
        assertThat(approvals.isApproved(organizer)).isFalse();

        decisions.approve(organizer, admin);

        assertThat(approvals.isApproved(organizer)).isTrue();
        assertThatCode(() -> approvals.requireApproved(organizer)).doesNotThrowAnyException();
    }

    @Test
    void shouldNotApproveARejectedOrganizer() {
        UUID organizer = data.pendingOrganizer();
        decisions.reject(organizer, data.account(Role.BUYER), "Incomplete data");

        assertThat(approvals.isApproved(organizer)).isFalse();
    }

    @Test
    void shouldNotApproveABuyerOrAnUnknownAccount() {
        assertThat(approvals.isApproved(data.account(Role.BUYER))).isFalse();
        assertThat(approvals.isApproved(UUID.randomUUID())).isFalse();
    }
}
