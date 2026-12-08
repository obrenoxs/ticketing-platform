package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.platform.api.OutboxTaskType;

import java.util.UUID;

record ClaimedTask(UUID id, OutboxTaskType type, UUID referenceId, int attempts) {
}