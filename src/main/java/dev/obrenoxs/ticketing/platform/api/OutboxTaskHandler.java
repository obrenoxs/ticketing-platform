package dev.obrenoxs.ticketing.platform.api;

import java.util.UUID;

public interface OutboxTaskHandler {

    OutboxTaskType type();

    void handle(UUID referenceId);
}