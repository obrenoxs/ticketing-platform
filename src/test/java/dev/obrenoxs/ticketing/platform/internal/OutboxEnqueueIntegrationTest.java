package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.api.Outbox;
import dev.obrenoxs.ticketing.platform.api.OutboxTaskType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboxEnqueueIntegrationTest extends AbstractIntegrationTest {

    @Autowired Outbox outbox;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager txManager;

    private TransactionTemplate tx;

    @BeforeEach
    void setUp() {
        tx = new TransactionTemplate(txManager);
    }

    private boolean enqueueInTx(OutboxTaskType type, UUID reference) {
        return Boolean.TRUE.equals(tx.execute(status -> outbox.enqueue(type, reference)));
    }

    private int countByReference(UUID reference) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM outbox_task WHERE reference_id = ?", Integer.class, reference);
    }

    @Test
    void shouldCreateAPendingTask() {
        UUID reference = UUID.randomUUID();

        assertThat(enqueueInTx(OutboxTaskType.ISSUE_INVOICE, reference)).isTrue();

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT type, status, attempts, dedup_key FROM outbox_task WHERE reference_id = ?", reference);
        assertThat(row).containsEntry("type", "ISSUE_INVOICE")
                .containsEntry("status", "PENDING")
                .containsEntry("attempts", 0)
                .containsEntry("dedup_key", "ISSUE_INVOICE:" + reference);
    }

    @Test
    void shouldIgnoreTheSameTaskEnqueuedTwice() {
        UUID reference = UUID.randomUUID();

        assertThat(enqueueInTx(OutboxTaskType.ISSUE_INVOICE, reference)).isTrue();
        assertThat(enqueueInTx(OutboxTaskType.ISSUE_INVOICE, reference)).isFalse();

        assertThat(countByReference(reference)).isEqualTo(1);
    }

    @Test
    void shouldAllowDifferentTypesForTheSameReference() {
        UUID reference = UUID.randomUUID();

        assertThat(enqueueInTx(OutboxTaskType.ISSUE_INVOICE, reference)).isTrue();
        assertThat(enqueueInTx(OutboxTaskType.SEND_TICKETS_EMAIL, reference)).isTrue();

        assertThat(countByReference(reference)).isEqualTo(2);
    }

    @Test
    void shouldAcceptAnExplicitDedupKey() {
        UUID reference = UUID.randomUUID();
        String dedupKey = "custom-" + UUID.randomUUID();

        Boolean first = tx.execute(s -> outbox.enqueue(OutboxTaskType.PROCESS_REFUND, reference, dedupKey));
        Boolean second = tx.execute(s -> outbox.enqueue(OutboxTaskType.PROCESS_REFUND, reference, dedupKey));

        assertThat(first).isTrue();
        assertThat(second).isFalse();
    }

    @Test
    void shouldAcceptEveryTaskTypeAllowedByTheMigration() {
        for (OutboxTaskType type : OutboxTaskType.values()) {
            assertThat(enqueueInTx(type, UUID.randomUUID())).isTrue();
        }
    }

    @Test
    void shouldRefuseToEnqueueOutsideATransaction() {
        assertThatThrownBy(() -> outbox.enqueue(OutboxTaskType.ISSUE_INVOICE, UUID.randomUUID()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void shouldDiscardTheTaskWhenTheBusinessTransactionFails() {
        UUID reference = UUID.randomUUID();

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            outbox.enqueue(OutboxTaskType.ISSUE_INVOICE, reference);
            throw new IllegalStateException("business failure");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(countByReference(reference)).isZero();
    }
}