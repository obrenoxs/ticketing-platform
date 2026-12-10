package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.platform.internal.scheduling.ScheduledTaskRunner;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class ScheduledTaskRunnerTest {

    private SimpleMeterRegistry registry;
    private ScheduledTaskRunner runner;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        runner = new ScheduledTaskRunner(registry);
    }

    private Timer timer(String task, String outcome) {
        return registry.get("scheduled.task.duration")
                .tag("task", task).tag("outcome", outcome).timer();
    }

    @Test
    void shouldRunTheTaskAndRecordASuccess() {
        AtomicInteger runs = new AtomicInteger();

        runner.run("demo", runs::incrementAndGet);

        assertThat(runs).hasValue(1);
        assertThat(timer("demo", "success").count()).isEqualTo(1);
    }

    @Test
    void shouldSwallowTheExceptionAndRecordAFailure() {
        assertThatCode(() -> runner.run("demo", () -> {
            throw new IllegalStateException("boom");
        })).doesNotThrowAnyException();

        assertThat(timer("demo", "failure").count()).isEqualTo(1);
    }

    @Test
    void shouldKeepRunningAfterAFailure() {
        AtomicInteger runs = new AtomicInteger();

        runner.run("demo", () -> { throw new IllegalStateException("boom"); });
        runner.run("demo", runs::incrementAndGet);

        assertThat(runs).hasValue(1);
        assertThat(timer("demo", "failure").count()).isEqualTo(1);
        assertThat(timer("demo", "success").count()).isEqualTo(1);
    }

    @Test
    void shouldKeepMetricsSeparatePerTaskName() {
        runner.run("first", () -> { });
        runner.run("second", () -> { });

        assertThat(timer("first", "success").count()).isEqualTo(1);
        assertThat(timer("second", "success").count()).isEqualTo(1);
    }
}