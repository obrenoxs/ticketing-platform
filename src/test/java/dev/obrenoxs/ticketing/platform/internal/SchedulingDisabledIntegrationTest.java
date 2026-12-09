package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

class SchedulingDisabledIntegrationTest extends AbstractIntegrationTest {

    @Autowired ApplicationContext context;

    @Test
    void shouldNotStartTheSchedulerWhenSchedulingIsDisabled() {
        assertThat(context.getBeanNamesForType(OutboxScheduler.class)).isEmpty();
        assertThat(context.getBeanNamesForType(SchedulingConfig.class)).isEmpty();
    }
}