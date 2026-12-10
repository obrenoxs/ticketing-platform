package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.internal.outbox.ClaimedTask;
import dev.obrenoxs.ticketing.platform.internal.outbox.OutboxTaskStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxTaskStoreIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    OutboxTaskStore store;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM outbox_task");
    }

    private UUID insertTask(String status, int secondsFromNow) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO outbox_task (id, type, reference_id, dedup_key, status, next_attempt_at)
                VALUES (?, 'ISSUE_INVOICE', ?, ?, ?, now() + make_interval(secs => ?))
                """, id, UUID.randomUUID(), "t-" + id, status, secondsFromNow);
        return id;
    }

    private Map<String, Object> row(UUID id) {
        return jdbc.queryForMap("""
                SELECT status, attempts, last_error, claimed_at IS NOT NULL AS claimed,
                       completed_at IS NOT NULL AS completed
                  FROM outbox_task WHERE id = ?
                """, id);
    }

    private UUID insertProcessingTask(int claimedSecondsAgo, int attempts) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO outbox_task (id, type, reference_id, dedup_key, status, attempts, claimed_at)
            VALUES (?, 'ISSUE_INVOICE', ?, ?, 'PROCESSING', ?, now() - make_interval(secs => ?))
            """, id, UUID.randomUUID(), "t-" + id, attempts, claimedSecondsAgo);
        return id;
    }

    @Test
    void shouldClaimDueTasksAndMarkThemAsProcessing() {
        UUID first = insertTask("PENDING", -10);
        UUID second = insertTask("PENDING", -5);

        List<ClaimedTask> claimed = store.claim(10);

        assertThat(claimed).extracting(ClaimedTask::id).containsExactlyInAnyOrder(first, second);
        assertThat(row(first)).containsEntry("status", "PROCESSING").containsEntry("claimed", true);
    }

    @Test
    void shouldNotClaimTasksScheduledForTheFuture() {
        insertTask("PENDING", 600);

        assertThat(store.claim(10)).isEmpty();
    }

    @Test
    void shouldNotClaimTasksThatAreNotPending() {
        insertTask("PROCESSING", -10);
        insertTask("DONE", -10);
        insertTask("FAILED", -10);

        assertThat(store.claim(10)).isEmpty();
    }

    @Test
    void shouldRespectTheLimitAndClaimTheOldestFirst() {
        UUID oldest = insertTask("PENDING", -300);
        UUID middle = insertTask("PENDING", -200);
        UUID newest = insertTask("PENDING", -100);

        List<ClaimedTask> claimed = store.claim(2);

        assertThat(claimed).extracting(ClaimedTask::id).containsExactlyInAnyOrder(oldest, middle);
        assertThat(row(newest)).containsEntry("status", "PENDING");
    }

    @Test
    void shouldNeverClaimTheSameTaskTwice() {
        insertTask("PENDING", -10);

        assertThat(store.claim(10)).hasSize(1);
        assertThat(store.claim(10)).isEmpty();
    }

    @Test
    void shouldShareTasksBetweenConcurrentClaimersWithoutOverlap() throws Exception {
        for (int i = 0; i < 20; i++) {
            insertTask("PENDING", -10);
        }
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Future<List<UUID>>> futures = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            futures.add(pool.submit(() -> {
                List<UUID> mine = new ArrayList<>();
                List<ClaimedTask> batch;
                while (!(batch = store.claim(5)).isEmpty()) {
                    batch.forEach(task -> mine.add(task.id()));
                }
                return mine;
            }));
        }
        List<UUID> all = new ArrayList<>();
        for (Future<List<UUID>> future : futures) {
            all.addAll(future.get(30, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(all).hasSize(20).doesNotHaveDuplicates();
    }

    @Test
    void shouldMarkAClaimedTaskAsDone() {
        UUID id = insertTask("PENDING", -10);
        store.claim(10);

        assertThat(store.markDone(id)).isTrue();
        assertThat(store.markDone(id)).isFalse();
        assertThat(row(id)).containsEntry("status", "DONE").containsEntry("completed", true);
    }

    @Test
    void shouldRescheduleWithDelayAndCountTheAttempt() {
        UUID id = insertTask("PENDING", -10);
        store.claim(10);

        assertThat(store.reschedule(id, Duration.ofSeconds(30), "boom")).isTrue();

        assertThat(row(id)).containsEntry("status", "PENDING")
                .containsEntry("attempts", 1)
                .containsEntry("last_error", "boom")
                .containsEntry("claimed", false);
        assertThat(store.claim(10)).isEmpty();
    }

    @Test
    void shouldMarkATaskAsFailedAndCountTheAttempt() {
        UUID id = insertTask("PENDING", -10);
        store.claim(10);

        assertThat(store.markFailed(id, "gave up")).isTrue();

        assertThat(row(id)).containsEntry("status", "FAILED").containsEntry("attempts", 1);
    }

    @Test
    void shouldOnlyUpdateTasksThatAreProcessing() {
        UUID id = insertTask("PENDING", -10);

        assertThat(store.markDone(id)).isFalse();
        assertThat(store.reschedule(id, Duration.ofSeconds(30), "x")).isFalse();
        assertThat(store.markFailed(id, "x")).isFalse();
    }

    @Test
    void shouldTruncateLongErrorsTo500Characters() {
        UUID id = insertTask("PENDING", -10);
        store.claim(10);

        store.reschedule(id, Duration.ofSeconds(30), "x".repeat(1000));

        String error = jdbc.queryForObject("SELECT last_error FROM outbox_task WHERE id = ?", String.class, id);
        assertThat(error).hasSize(500);
    }

    @Test
    void shouldReturnAStuckTaskToPendingAndCountTheAttempt() {
        UUID id = insertProcessingTask(600, 0);

        assertThat(store.recoverStuck(5, Duration.ofMinutes(5))).isEqualTo(1);

        assertThat(row(id)).containsEntry("status", "PENDING")
                .containsEntry("attempts", 1)
                .containsEntry("claimed", false);
        assertThat((String) row(id).get("last_error")).contains("stuck");
        assertThat(store.claim(10)).extracting(ClaimedTask::id).containsExactly(id);
    }

    @Test
    void shouldNotTouchATaskClaimedRecently() {
        UUID id = insertProcessingTask(60, 0);

        assertThat(store.recoverStuck(5, Duration.ofMinutes(5))).isZero();

        assertThat(row(id)).containsEntry("status", "PROCESSING");
    }

    @Test
    void shouldFailAStuckTaskThatReachedTheAttemptLimit() {
        UUID id = insertProcessingTask(600, 4);

        store.recoverStuck(5, Duration.ofMinutes(5));

        assertThat(row(id)).containsEntry("status", "FAILED").containsEntry("attempts", 5);
    }

    @Test
    void shouldOnlyRecoverTasksThatAreProcessing() {
        insertTask("PENDING", -600);
        insertTask("DONE", -600);

        assertThat(store.recoverStuck(5, Duration.ofMinutes(5))).isZero();
    }
}