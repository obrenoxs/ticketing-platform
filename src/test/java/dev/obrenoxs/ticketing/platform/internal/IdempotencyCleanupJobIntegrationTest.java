package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.internal.idempotency.IdempotencyCleanupJob;
import dev.obrenoxs.ticketing.platform.internal.idempotency.IdempotencyKeyStore;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyCleanupJobIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    IdempotencyCleanupJob job;
    @Autowired
    IdempotencyKeyStore store;
    @Autowired JdbcTemplate jdbc;

    @Test
    void shouldDeleteOnlyKeysOlderThanTheConfiguredRetention() {
        UUID account = PlatformTestData.newAccount(jdbc);
        UUID expired = UUID.randomUUID();
        UUID recent = UUID.randomUUID();
        store.insertInProgress(account, expired, "RESERVE", new byte[]{1});
        store.insertInProgress(account, recent, "RESERVE", new byte[]{1});
        jdbc.update("UPDATE idempotency_key SET created_at = now() - interval '25 hours' "
                + "WHERE account_id = ? AND key = ?", account, expired);

        job.run();

        assertThat(store.find(account, expired, Duration.ofSeconds(60))).isEmpty();
        assertThat(store.find(account, recent, Duration.ofSeconds(60))).isPresent();
    }

    @Test
    void shouldRunHourlyUnderTheExpectedName() {
        assertThat(job.name()).isEqualTo("idempotency-cleanup");
        assertThat(job.interval()).isEqualTo(Duration.ofHours(1));
    }
}