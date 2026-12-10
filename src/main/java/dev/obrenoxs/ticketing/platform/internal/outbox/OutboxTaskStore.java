package dev.obrenoxs.ticketing.platform.internal.outbox;

import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Repository
class OutboxTaskStore {

    private final JdbcClient jdbc;

    OutboxTaskStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    boolean insert(UUID id, OutboxTaskType type, UUID referenceId, String dedupKey) {
        return jdbc.sql("""
                        INSERT INTO outbox_task (id, type, reference_id, dedup_key, status)
                        VALUES (?, ?, ?, ?, 'PENDING')
                        ON CONFLICT (dedup_key) DO NOTHING
                        """)
                .param(id).param(type.name()).param(referenceId).param(dedupKey)
                .update() == 1;
    }

    List<ClaimedTask> claim(int limit) {
        return jdbc.sql("""
                        UPDATE outbox_task
                           SET status = 'PROCESSING', claimed_at = now(), updated_at = now()
                         WHERE id IN (SELECT id FROM outbox_task
                                       WHERE status = 'PENDING' AND next_attempt_at <= now()
                                       ORDER BY next_attempt_at
                                       LIMIT ?
                                       FOR UPDATE SKIP LOCKED)
                        RETURNING id, type, reference_id, attempts
                        """)
                .param(limit)
                .query((rs, row) -> new ClaimedTask(
                        rs.getObject("id", UUID.class),
                        OutboxTaskType.valueOf(rs.getString("type")),
                        rs.getObject("reference_id", UUID.class),
                        rs.getInt("attempts")))
                .list();
    }

    boolean markDone(UUID id) {
        return jdbc.sql("""
                        UPDATE outbox_task
                           SET status = 'DONE', completed_at = now(), updated_at = now()
                         WHERE id = ? AND status = 'PROCESSING'
                        """)
                .param(id)
                .update() == 1;
    }

    boolean reschedule(UUID id, Duration delay, String error) {
        return jdbc.sql("""
                        UPDATE outbox_task
                           SET status = 'PENDING', attempts = attempts + 1,
                               next_attempt_at = now() + make_interval(secs => ?),
                               last_error = left(?, 500), claimed_at = NULL, updated_at = now()
                         WHERE id = ? AND status = 'PROCESSING'
                        """)
                .param(delay.toMillis() / 1000.0).param(error).param(id)
                .update() == 1;
    }

    boolean markFailed(UUID id, String error) {
        return jdbc.sql("""
                        UPDATE outbox_task
                           SET status = 'FAILED', attempts = attempts + 1,
                               last_error = left(?, 500), updated_at = now()
                         WHERE id = ? AND status = 'PROCESSING'
                        """)
                .param(error).param(id)
                .update() == 1;
    }

    int recoverStuck(int maxAttempts, Duration stuckAfter) {
        return jdbc.sql("""
                    UPDATE outbox_task
                       SET status = CASE WHEN attempts + 1 >= ? THEN 'FAILED' ELSE 'PENDING' END,
                           attempts = attempts + 1,
                           next_attempt_at = now(),
                           last_error = 'Recovered after being stuck in PROCESSING',
                           claimed_at = NULL,
                           updated_at = now()
                     WHERE status = 'PROCESSING'
                       AND claimed_at < now() - make_interval(secs => ?)
                    """)
                .param(maxAttempts).param(stuckAfter.toMillis() / 1000.0)
                .update();
    }
}