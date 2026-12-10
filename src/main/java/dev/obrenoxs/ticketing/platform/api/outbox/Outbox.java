package dev.obrenoxs.ticketing.platform.api.outbox;

import java.util.UUID;

public interface Outbox {

    boolean enqueue(OutboxTaskType type, UUID referenceId);

    boolean enqueue(OutboxTaskType type, UUID referenceId, String dedupKey);
}