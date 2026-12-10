package dev.obrenoxs.ticketing.platform.internal.outbox;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.api.outbox.Outbox;
import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskHandler;
import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@TestPropertySource(properties = {
        "app.scheduling.enabled=true",
        "app.outbox.recovery-interval=1s"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public class OutboxSchedulerIntegrationTest extends AbstractIntegrationTest {

    @TestConfiguration
    static class HandlerConfig {

        static final List<UUID> HANDLED = new CopyOnWriteArrayList<>();

        @Bean
        OutboxTaskHandler invoiceHandler() {
            return new OutboxTaskHandler() {
                @Override
                public OutboxTaskType type() {
                    return OutboxTaskType.ISSUE_INVOICE;
                }

                @Override
                public void handle(UUID referenceId) {
                    HANDLED.add(referenceId);
                }
            };
        }
    }

    @Autowired Outbox outbox;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager txManager;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM outbox_task");
        HandlerConfig.HANDLED.clear();
    }

    private String statusOf(UUID reference) {
        List<String> rows = jdbc.queryForList(
                "SELECT status FROM outbox_task WHERE reference_id = ?", String.class, reference);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Test
    void shouldProcessPendingTasksWithoutAnyoneCallingTheExecutor() {
        UUID reference = UUID.randomUUID();

        new TransactionTemplate(txManager).executeWithoutResult(
                status -> outbox.enqueue(OutboxTaskType.ISSUE_INVOICE, reference));

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(statusOf(reference)).isEqualTo("DONE"));
        assertThat(HandlerConfig.HANDLED).containsExactly(reference);
    }

    @Test
    void shouldRecoverAndFinishATaskLeftStuckByACrashedServer() {
        UUID reference = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO outbox_task (id, type, reference_id, dedup_key, status, claimed_at)
                VALUES (?, 'ISSUE_INVOICE', ?, ?, 'PROCESSING', now() - interval '10 minutes')
                """, id, reference, "t-" + id);

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                assertThat(statusOf(reference)).isEqualTo("DONE"));
        assertThat(HandlerConfig.HANDLED).containsExactly(reference);
    }
}