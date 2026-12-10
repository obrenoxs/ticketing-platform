package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.api.config.AppProperties;
import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskHandler;
import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskType;
import dev.obrenoxs.ticketing.platform.internal.outbox.OutboxExecutor;
import dev.obrenoxs.ticketing.platform.internal.outbox.OutboxTaskStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboxExecutorIntegrationTest extends AbstractIntegrationTest {

    static class TestHandler implements OutboxTaskHandler {
        final List<UUID> handled = new CopyOnWriteArrayList<>();
        private final OutboxTaskType type;
        private final Consumer<UUID> action;

        TestHandler(OutboxTaskType type, Consumer<UUID> action) {
            this.type = type;
            this.action = action;
        }

        static TestHandler succeeding(OutboxTaskType type) {
            return new TestHandler(type, id -> { });
        }

        static TestHandler failing(OutboxTaskType type) {
            return new TestHandler(type, id -> { throw new IllegalStateException("provider down"); });
        }

        @Override
        public OutboxTaskType type() {
            return type;
        }

        @Override
        public void handle(UUID referenceId) {
            handled.add(referenceId);
            action.accept(referenceId);
        }
    }

    @Autowired
    OutboxTaskStore store;
    @Autowired AppProperties props;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM outbox_task");
    }

    private OutboxExecutor executorWith(OutboxTaskHandler... handlers) {
        return new OutboxExecutor(store, List.of(handlers), props);
    }

    private UUID insertTask(OutboxTaskType type, UUID reference, int secondsFromNow, int attempts) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO outbox_task (id, type, reference_id, dedup_key, status, attempts, next_attempt_at)
                VALUES (?, ?, ?, ?, 'PENDING', ?, now() + make_interval(secs => ?))
                """, id, type.name(), reference, "t-" + id, attempts, secondsFromNow);
        return id;
    }

    private UUID insertDueTask(OutboxTaskType type, UUID reference) {
        return insertTask(type, reference, -10, 0);
    }

    private Map<String, Object> row(UUID id) {
        return jdbc.queryForMap("SELECT status, attempts, last_error FROM outbox_task WHERE id = ?", id);
    }

    private boolean retryScheduledBetween(UUID id, int minSeconds, int maxSeconds) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT next_attempt_at BETWEEN now() + make_interval(secs => ?)
                                           AND now() + make_interval(secs => ?)
                  FROM outbox_task WHERE id = ?
                """, Boolean.class, minSeconds, maxSeconds, id));
    }

    @Test
    void shouldRunTheHandlerAndMarkTheTaskDone() {
        UUID reference = UUID.randomUUID();
        UUID id = insertDueTask(OutboxTaskType.ISSUE_INVOICE, reference);
        TestHandler handler = TestHandler.succeeding(OutboxTaskType.ISSUE_INVOICE);

        int processed = executorWith(handler).processBatch(10);

        assertThat(processed).isEqualTo(1);
        assertThat(handler.handled).containsExactly(reference);
        assertThat(row(id)).containsEntry("status", "DONE");
    }

    @Test
    void shouldRouteEachTaskToTheHandlerOfItsType() {
        UUID invoiceRef = UUID.randomUUID();
        UUID emailRef = UUID.randomUUID();
        insertDueTask(OutboxTaskType.ISSUE_INVOICE, invoiceRef);
        insertDueTask(OutboxTaskType.SEND_TICKETS_EMAIL, emailRef);
        TestHandler invoice = TestHandler.succeeding(OutboxTaskType.ISSUE_INVOICE);
        TestHandler email = TestHandler.succeeding(OutboxTaskType.SEND_TICKETS_EMAIL);

        executorWith(invoice, email).processBatch(10);

        assertThat(invoice.handled).containsExactly(invoiceRef);
        assertThat(email.handled).containsExactly(emailRef);
    }

    @Test
    void shouldNotRunTasksThatAreNotDueYet() {
        insertTask(OutboxTaskType.ISSUE_INVOICE, UUID.randomUUID(), 600, 0);
        TestHandler handler = TestHandler.succeeding(OutboxTaskType.ISSUE_INVOICE);

        assertThat(executorWith(handler).processBatch(10)).isZero();
        assertThat(handler.handled).isEmpty();
    }

    @Test
    void shouldRescheduleAFailedTaskWithTheBaseBackoff() {
        UUID id = insertDueTask(OutboxTaskType.ISSUE_INVOICE, UUID.randomUUID());

        executorWith(TestHandler.failing(OutboxTaskType.ISSUE_INVOICE)).processBatch(10);

        assertThat(row(id)).containsEntry("status", "PENDING").containsEntry("attempts", 1);
        assertThat((String) row(id).get("last_error")).contains("provider down");
        assertThat(retryScheduledBetween(id, 25, 35)).isTrue();
    }

    @Test
    void shouldDoubleTheBackoffOnEachFailure() {
        UUID id = insertTask(OutboxTaskType.ISSUE_INVOICE, UUID.randomUUID(), -10, 2);

        executorWith(TestHandler.failing(OutboxTaskType.ISSUE_INVOICE)).processBatch(10);

        assertThat(row(id)).containsEntry("attempts", 3);
        assertThat(retryScheduledBetween(id, 115, 125)).isTrue();
    }

    @Test
    void shouldMarkTheTaskAsFailedOnTheLastAttempt() {
        int lastAttempt = props.outbox().maxAttempts() - 1;
        UUID id = insertTask(OutboxTaskType.ISSUE_INVOICE, UUID.randomUUID(), -10, lastAttempt);

        executorWith(TestHandler.failing(OutboxTaskType.ISSUE_INVOICE)).processBatch(10);

        assertThat(row(id)).containsEntry("status", "FAILED")
                .containsEntry("attempts", props.outbox().maxAttempts());
    }

    @Test
    void shouldCountATaskWithoutHandlerAsAFailure() {
        UUID id = insertDueTask(OutboxTaskType.PROCESS_REFUND, UUID.randomUUID());

        executorWith(TestHandler.succeeding(OutboxTaskType.ISSUE_INVOICE)).processBatch(10);

        assertThat(row(id)).containsEntry("status", "PENDING").containsEntry("attempts", 1);
        assertThat((String) row(id).get("last_error")).contains("No handler");
    }

    @Test
    void shouldSucceedOnALaterAttemptAfterAFailure() {
        AtomicInteger calls = new AtomicInteger();
        TestHandler flaky = new TestHandler(OutboxTaskType.ISSUE_INVOICE, id -> {
            if (calls.incrementAndGet() == 1) {
                throw new IllegalStateException("temporary");
            }
        });
        UUID id = insertDueTask(OutboxTaskType.ISSUE_INVOICE, UUID.randomUUID());
        OutboxExecutor executor = executorWith(flaky);

        executor.processBatch(10);
        assertThat(row(id)).containsEntry("status", "PENDING");

        jdbc.update("UPDATE outbox_task SET next_attempt_at = now() WHERE id = ?", id);
        executor.processBatch(10);

        assertThat(row(id)).containsEntry("status", "DONE").containsEntry("attempts", 1);
        assertThat(calls).hasValue(2);
    }

    @Test
    void shouldRefuseTwoHandlersForTheSameType() {
        assertThatThrownBy(() -> executorWith(
                TestHandler.succeeding(OutboxTaskType.ISSUE_INVOICE),
                TestHandler.succeeding(OutboxTaskType.ISSUE_INVOICE)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void shouldRunATaskAgainAfterTheServerDiedWhileProcessingIt() {
        UUID reference = UUID.randomUUID();
        UUID id = insertDueTask(OutboxTaskType.ISSUE_INVOICE, reference);
        store.claim(10);
        jdbc.update("UPDATE outbox_task SET claimed_at = now() - interval '10 minutes' WHERE id = ?", id);
        TestHandler handler = TestHandler.succeeding(OutboxTaskType.ISSUE_INVOICE);
        OutboxExecutor executor = executorWith(handler);

        assertThat(executor.processBatch(10)).isZero();
        assertThat(executor.recoverStuck()).isEqualTo(1);
        assertThat(executor.processBatch(10)).isEqualTo(1);

        assertThat(handler.handled).containsExactly(reference);
        assertThat(row(id)).containsEntry("status", "DONE");
    }
}