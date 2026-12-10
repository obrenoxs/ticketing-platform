package dev.obrenoxs.ticketing.platform.internal.scheduling;

import dev.obrenoxs.ticketing.platform.api.scheduling.ScheduledJob;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
@ConditionalOnSchedulingEnabled
class ScheduledJobsConfigurer implements SchedulingConfigurer {

    private final List<ScheduledJob> jobs;
    private final ScheduledTaskRunner runner;

    ScheduledJobsConfigurer(List<ScheduledJob> jobs, ScheduledTaskRunner runner) {
        Set<String> names = new HashSet<>();
        for (ScheduledJob job : jobs) {
            if (!names.add(job.name())) {
                throw new IllegalStateException("Duplicate scheduled job name: " + job.name());
            }
        }
        this.jobs = jobs;
        this.runner = runner;
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        for (ScheduledJob job : jobs) {
            registrar.addFixedDelayTask(() -> runner.run(job.name(), job::run), job.interval());
        }
    }
}