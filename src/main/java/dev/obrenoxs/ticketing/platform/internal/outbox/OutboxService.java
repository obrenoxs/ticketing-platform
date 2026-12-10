package dev.obrenoxs.ticketing.platform.internal.outbox;

import dev.obrenoxs.ticketing.platform.api.outbox.Outbox;
import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskType;
import dev.obrenoxs.ticketing.platform.internal.OutboxTaskStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
class OutboxService implements Outbox {

    private final OutboxTaskStore store;

    OutboxService(OutboxTaskStore store) {
        this.store = store;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean enqueue(OutboxTaskType type, UUID referenceId) {
        return store.insert(UUID.randomUUID(), type, referenceId, type + ":" + referenceId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean enqueue(OutboxTaskType type, UUID referenceId, String dedupKey) {
        return store.insert(UUID.randomUUID(), type, referenceId, dedupKey);
    }
}