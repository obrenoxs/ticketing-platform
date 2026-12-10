package dev.obrenoxs.ticketing.platform.internal.idempotency;

import dev.obrenoxs.ticketing.platform.api.config.AppProperties;
import dev.obrenoxs.ticketing.platform.api.scheduling.ScheduledJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
class IdempotencyCleanupJob implements ScheduledJob {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyCleanupJob.class);

    private final IdempotencyKeyStore store;
    private final Duration retention;
    private final Duration interval;

    IdempotencyCleanupJob(IdempotencyKeyStore store, AppProperties props) {
        this.store = store;
        this.retention = props.idempotency().retention();
        this.interval = props.cleanup().interval();
    }

    @Override
    public String name() {
        return "idempotency-cleanup";
    }

    @Override
    public Duration interval() {
        return interval;
    }

    @Override
    public void run() {
        int deleted = store.deleteOlderThan(retention);
        if (deleted > 0) {
            log.info("Deleted {} expired idempotency key(s)", deleted);
        }
    }
}