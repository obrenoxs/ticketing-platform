package dev.obrenoxs.ticketing.platform.internal.outbox;

import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskType;

import java.util.UUID;

record ClaimedTask(UUID id, OutboxTaskType type, UUID referenceId, int attempts) {
}