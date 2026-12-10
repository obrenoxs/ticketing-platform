package dev.obrenoxs.ticketing.platform.api.outbox;

import java.util.UUID;

public interface OutboxTaskHandler {

    OutboxTaskType type();

    void handle(UUID referenceId);
}