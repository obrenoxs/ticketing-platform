package dev.obrenoxs.ticketing.platform.internal.scheduling;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ScheduledTaskRunner {

    private static final Logger log = LoggerFactory.getLogger(ScheduledTaskRunner.class);

    private final MeterRegistry registry;

    ScheduledTaskRunner(MeterRegistry registry) {
        this.registry = registry;
    }

    public void run(String name, Runnable task) {
        Timer.Sample sample = Timer.start(registry);
        String outcome = "failure";
        try {
            task.run();
            outcome = "success";
        } catch (RuntimeException e) {
            log.error("Scheduled task {} failed", name, e);
        } finally {
            sample.stop(registry.timer("scheduled.task.duration", "task", name, "outcome", outcome));
        }
    }
}