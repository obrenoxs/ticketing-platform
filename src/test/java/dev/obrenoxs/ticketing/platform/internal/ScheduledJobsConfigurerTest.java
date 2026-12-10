package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.platform.api.scheduling.ScheduledJob;
import dev.obrenoxs.ticketing.platform.internal.scheduling.ScheduledJobsConfigurer;
import dev.obrenoxs.ticketing.platform.internal.scheduling.ScheduledTaskRunner;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScheduledJobsConfigurerTest {

    record FakeJob(String name, Duration interval, Runnable action) implements ScheduledJob {
        @Override
        public void run() {
            action.run();
        }
    }

    private SimpleMeterRegistry registry;
    private ScheduledTaskRunner runner;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        runner = new ScheduledTaskRunner(registry);
    }

    @Test
    void shouldRegisterOneFixedDelayTaskPerJob() {
        ScheduledJobsConfigurer configurer = new ScheduledJobsConfigurer(List.of(
                new FakeJob("first", Duration.ofHours(1), () -> { }),
                new FakeJob("second", Duration.ofSeconds(15), () -> { })), runner);
        ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();

        configurer.configureTasks(registrar);

        assertThat(registrar.getFixedDelayTaskList())
                .extracting(task -> task.getIntervalDuration())
                .containsExactlyInAnyOrder(Duration.ofHours(1), Duration.ofSeconds(15));
    }

    @Test
    void shouldRunTheJobThroughTheRunnerSoItIsMeasured() {
        AtomicInteger runs = new AtomicInteger();
        ScheduledJobsConfigurer configurer = new ScheduledJobsConfigurer(List.of(
                new FakeJob("demo", Duration.ofHours(1), runs::incrementAndGet)), runner);
        ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();
        configurer.configureTasks(registrar);

        registrar.getFixedDelayTaskList().get(0).getRunnable().run();

        assertThat(runs).hasValue(1);
        assertThat(registry.get("scheduled.task.duration")
                .tag("task", "demo").tag("outcome", "success").timer().count()).isEqualTo(1);
    }

    @Test
    void shouldRefuseTwoJobsWithTheSameName() {
        assertThatThrownBy(() -> new ScheduledJobsConfigurer(List.of(
                new FakeJob("same", Duration.ofHours(1), () -> { }),
                new FakeJob("same", Duration.ofHours(2), () -> { })), runner))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("same");
    }
}