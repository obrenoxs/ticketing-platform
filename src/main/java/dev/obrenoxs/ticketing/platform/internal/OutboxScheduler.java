package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.platform.api.AppProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.scheduling", name = "enabled", havingValue = "true", matchIfMissing = true)
class OutboxScheduler implements SchedulingConfigurer {

    private final OutboxExecutor executor;
    private final ScheduledTaskRunner runner;
    private final AppProperties.Outbox config;

    OutboxScheduler(OutboxExecutor executor, ScheduledTaskRunner runner, AppProperties props) {
        this.executor = executor;
        this.runner = runner;
        this.config = props.outbox();
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addFixedDelayTask(
                () -> runner.run("outbox-process", () -> executor.processBatch(config.batchSize())),
                config.pollInterval());
        registrar.addFixedDelayTask(
                () -> runner.run("outbox-recover", executor::recoverStuck),
                config.recoveryInterval());
    }
}