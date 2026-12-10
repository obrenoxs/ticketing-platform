package dev.obrenoxs.ticketing.platform.internal.outbox;

import dev.obrenoxs.ticketing.platform.api.config.AppProperties;
import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskHandler;
import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
class OutboxExecutor {

    private static final Logger log = LoggerFactory.getLogger(OutboxExecutor.class);

    private final OutboxTaskStore store;
    private final Map<OutboxTaskType, OutboxTaskHandler> handlers = new EnumMap<>(OutboxTaskType.class);
    private final int maxAttempts;
    private final Duration backoffBase;
    private final Duration stuckAfter;

    OutboxExecutor(OutboxTaskStore store, List<OutboxTaskHandler> handlerList, AppProperties props) {
        this.store = store;
        this.maxAttempts = props.outbox().maxAttempts();
        this.backoffBase = props.outbox().backoffBase();
        this.stuckAfter = props.outbox().stuckAfter();
        for (OutboxTaskHandler handler : handlerList) {
            if (handlers.put(handler.type(), handler) != null) {
                throw new IllegalStateException("More than one handler for " + handler.type());
            }
        }
    }

    int processBatch(int limit) {
        List<ClaimedTask> tasks = store.claim(limit);
        tasks.forEach(this::process);
        return tasks.size();
    }

    private void process(ClaimedTask task) {
        try {
            handlerFor(task.type()).handle(task.referenceId());
        } catch (RuntimeException e) {
            registerFailure(task, e);
            return;
        }
        store.markDone(task.id());
    }

    private OutboxTaskHandler handlerFor(OutboxTaskType type) {
        OutboxTaskHandler handler = handlers.get(type);
        if (handler == null) {
            throw new IllegalStateException("No handler for " + type);
        }
        return handler;
    }

    private void registerFailure(ClaimedTask task, RuntimeException e) {
        String error = e.getClass().getSimpleName() + ": " + e.getMessage();
        if (task.attempts() + 1 >= maxAttempts) {
            store.markFailed(task.id(), error);
            log.error("Outbox task {} ({}) failed permanently after {} attempts",
                    task.id(), task.type(), task.attempts() + 1, e);
            return;
        }
        Duration delay = backoffBase.multipliedBy(1L << task.attempts());
        store.reschedule(task.id(), delay, error);
        log.warn("Outbox task {} ({}) failed, retrying in {}", task.id(), task.type(), delay, e);
    }

    int recoverStuck() {
        int recovered = store.recoverStuck(maxAttempts, stuckAfter);
        if (recovered > 0) {
            log.warn("Recovered {} outbox task(s) stuck in PROCESSING", recovered);
        }
        return recovered;
    }
}