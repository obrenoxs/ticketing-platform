package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.platform.api.OutboxTaskType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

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
}