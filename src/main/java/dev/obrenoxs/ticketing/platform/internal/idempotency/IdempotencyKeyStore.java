package dev.obrenoxs.ticketing.platform.internal.idempotency;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Repository
public class IdempotencyKeyStore {

    private final JdbcClient jdbc;

    IdempotencyKeyStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public boolean insertInProgress(UUID accountId, UUID key, String operation, byte[] requestHash) {
        return jdbc.sql("""
                        INSERT INTO idempotency_key (account_id, key, operation, request_hash, status)
                        VALUES (?, ?, ?, ?, 'IN_PROGRESS')
                        ON CONFLICT DO NOTHING
                        """)
                .param(accountId).param(key).param(operation).param(requestHash)
                .update() == 1;
    }

    public Optional<StoredKey> find(UUID accountId, UUID key, Duration inProgressTimeout) {
        return jdbc.sql("""
                        SELECT operation, request_hash, status, response_status,
                               response_body::text AS response_body,
                               (status = 'IN_PROGRESS'
                                AND created_at < now() - make_interval(secs => ?)) AS abandoned
                          FROM idempotency_key
                         WHERE account_id = ? AND key = ?
                        """)
                .param(seconds(inProgressTimeout)).param(accountId).param(key)
                .query((rs, row) -> new StoredKey(
                        rs.getString("operation"),
                        rs.getBytes("request_hash"),
                        IdempotencyStatus.valueOf(rs.getString("status")),
                        rs.getObject("response_status", Integer.class),
                        rs.getString("response_body"),
                        rs.getBoolean("abandoned")))
                .optional();
    }

    public boolean retakeIfAbandoned(UUID accountId, UUID key, Duration inProgressTimeout) {
        return jdbc.sql("""
                        UPDATE idempotency_key
                           SET created_at = now()
                         WHERE account_id = ? AND key = ?
                           AND status = 'IN_PROGRESS'
                           AND created_at < now() - make_interval(secs => ?)
                        """)
                .param(accountId).param(key).param(seconds(inProgressTimeout))
                .update() == 1;
    }

    public boolean complete(UUID accountId, UUID key, int responseStatus, String responseBodyJson) {
        return jdbc.sql("""
                        UPDATE idempotency_key
                           SET status = 'COMPLETED', response_status = ?,
                               response_body = CAST(? AS jsonb)
                         WHERE account_id = ? AND key = ? AND status = 'IN_PROGRESS'
                        """)
                .param(responseStatus).param(responseBodyJson).param(accountId).param(key)
                .update() == 1;
    }

    public boolean release(UUID accountId, UUID key) {
        return jdbc.sql("""
                        DELETE FROM idempotency_key
                         WHERE account_id = ? AND key = ? AND status = 'IN_PROGRESS'
                        """)
                .param(accountId).param(key)
                .update() == 1;
    }

    public int deleteOlderThan(Duration retention) {
        return jdbc.sql("""
                        DELETE FROM idempotency_key
                         WHERE created_at < now() - make_interval(secs => ?)
                        """)
                .param(seconds(retention))
                .update();
    }

    private static double seconds(Duration duration) {
        return duration.toMillis() / 1000.0;
    }
}