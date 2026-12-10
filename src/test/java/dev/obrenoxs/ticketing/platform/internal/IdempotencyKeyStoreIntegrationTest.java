package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.internal.idempotency.IdempotencyKeyStore;
import dev.obrenoxs.ticketing.platform.internal.idempotency.IdempotencyStatus;
import dev.obrenoxs.ticketing.platform.internal.idempotency.StoredKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyKeyStoreIntegrationTest extends AbstractIntegrationTest {

    private static final byte[] HASH = {1, 2, 3};
    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    @Autowired
    IdempotencyKeyStore store;
    @Autowired JdbcTemplate jdbc;

    private UUID account;
    private UUID key;

    @BeforeEach
    void setUp() {
        account = PlatformTestData.newAccount(jdbc);
        key = UUID.randomUUID();
    }

    private void makeOlder(int seconds) {
        jdbc.update("UPDATE idempotency_key SET created_at = now() - make_interval(secs => ?) "
                + "WHERE account_id = ? AND key = ?", seconds, account, key);
    }

    @Test
    void shouldLetOnlyTheFirstRequestWinTheKey() {
        assertThat(store.insertInProgress(account, key, "RESERVE", HASH)).isTrue();
        assertThat(store.insertInProgress(account, key, "RESERVE", HASH)).isFalse();
    }

    @Test
    void shouldFindNothingForAnUnknownKey() {
        assertThat(store.find(account, key, TIMEOUT)).isEmpty();
    }

    @Test
    void shouldReportAFreshInProgressKeyAsNotAbandoned() {
        store.insertInProgress(account, key, "RESERVE", HASH);

        StoredKey stored = store.find(account, key, TIMEOUT).orElseThrow();

        assertThat(stored.status()).isEqualTo(IdempotencyStatus.IN_PROGRESS);
        assertThat(stored.abandoned()).isFalse();
        assertThat(stored.requestHash()).isEqualTo(HASH);
    }

    @Test
    void shouldReportAnOldInProgressKeyAsAbandoned() {
        store.insertInProgress(account, key, "RESERVE", HASH);
        makeOlder(120);

        assertThat(store.find(account, key, TIMEOUT).orElseThrow().abandoned()).isTrue();
    }

    @Test
    void shouldLetOnlyOneRequestRetakeAnAbandonedKey() {
        store.insertInProgress(account, key, "RESERVE", HASH);
        assertThat(store.retakeIfAbandoned(account, key, TIMEOUT)).isFalse(); // ainda fresca

        makeOlder(120);

        assertThat(store.retakeIfAbandoned(account, key, TIMEOUT)).isTrue();
        assertThat(store.retakeIfAbandoned(account, key, TIMEOUT)).isFalse(); // o relogio foi renovado
    }

    @Test
    void shouldCompleteOnceAndKeepTheResponse() {
        store.insertInProgress(account, key, "RESERVE", HASH);

        assertThat(store.complete(account, key, 201, "{\"id\":\"abc\"}")).isTrue();
        assertThat(store.complete(account, key, 201, "{\"id\":\"other\"}")).isFalse();

        StoredKey stored = store.find(account, key, TIMEOUT).orElseThrow();
        assertThat(stored.status()).isEqualTo(IdempotencyStatus.COMPLETED);
        assertThat(stored.responseStatus()).isEqualTo(201);
        assertThat(stored.responseBody()).contains("abc"); // o jsonb reformata espacos; nao compare o texto exato
    }

    @Test
    void shouldAllowACompletedResponseWithoutBody() {
        store.insertInProgress(account, key, "CANCEL", HASH);

        assertThat(store.complete(account, key, 204, null)).isTrue();
        assertThat(store.find(account, key, TIMEOUT).orElseThrow().responseBody()).isNull();
    }

    @Test
    void shouldNeverTreatACompletedKeyAsAbandoned() {
        store.insertInProgress(account, key, "RESERVE", HASH);
        store.complete(account, key, 201, "{}");
        makeOlder(3600);

        assertThat(store.find(account, key, TIMEOUT).orElseThrow().abandoned()).isFalse();
    }

    @Test
    void shouldReleaseOnlyKeysThatAreStillInProgress() {
        store.insertInProgress(account, key, "RESERVE", HASH);
        assertThat(store.release(account, key)).isTrue();
        assertThat(store.find(account, key, TIMEOUT)).isEmpty();

        store.insertInProgress(account, key, "RESERVE", HASH);
        store.complete(account, key, 201, "{}");
        assertThat(store.release(account, key)).isFalse();
        assertThat(store.find(account, key, TIMEOUT)).isPresent();
    }

    @Test
    void shouldDeleteOnlyKeysOlderThanTheRetention() {
        UUID recent = UUID.randomUUID();
        store.insertInProgress(account, key, "RESERVE", HASH);
        store.insertInProgress(account, recent, "RESERVE", HASH);
        makeOlder(25 * 3600);

        store.deleteOlderThan(Duration.ofHours(24));

        assertThat(store.find(account, key, TIMEOUT)).isEmpty();
        assertThat(store.find(account, recent, TIMEOUT)).isPresent();
    }
}