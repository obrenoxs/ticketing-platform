package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotencyKeyInUseException;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotencyKeyReuseException;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentExecutor;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentResponse;
import dev.obrenoxs.ticketing.platform.internal.idempotency.IdempotencyKeyStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.security.MessageDigest;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdempotentExecutorIntegrationTest extends AbstractIntegrationTest {

    record Req(String name, int quantity) {}
    record Res(String id) {}

    @Autowired IdempotentExecutor executor;
    @Autowired
    IdempotencyKeyStore store;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;

    private UUID account;
    private UUID key;
    private final AtomicInteger runs = new AtomicInteger();

    @BeforeEach
    void setUp() {
        account = PlatformTestData.newAccount(jdbc);
        key = UUID.randomUUID();
        runs.set(0);
    }

    private IdempotentResponse<Res> call(String operation, Req request) {
        return executor.execute(account, key, operation, request, 201, Res.class,
                () -> new Res("run-" + runs.incrementAndGet()));
    }

    @Test
    void shouldRunOnceAndReplayTheStoredResponse() {
        Req request = new Req("vip", 2);

        IdempotentResponse<Res> first = call("RESERVE", request);
        IdempotentResponse<Res> second = call("RESERVE", request);

        assertThat(runs).hasValue(1);
        assertThat(first.replayed()).isFalse();
        assertThat(second.replayed()).isTrue();
        assertThat(second.status()).isEqualTo(201);
        assertThat(second.body()).isEqualTo(first.body());
    }

    @Test
    void shouldRejectTheSameKeyWithADifferentBody() {
        call("RESERVE", new Req("vip", 2));

        assertThatThrownBy(() -> call("RESERVE", new Req("vip", 3)))
                .isInstanceOf(IdempotencyKeyReuseException.class);
        assertThat(runs).hasValue(1);
    }

    @Test
    void shouldRejectTheSameKeyWithADifferentOperation() {
        call("RESERVE", new Req("vip", 2));

        assertThatThrownBy(() -> call("PAY", new Req("vip", 2)))
                .isInstanceOf(IdempotencyKeyReuseException.class);
    }

    @Test
    void shouldReleaseTheKeyWhenTheActionFailsSoTheClientCanRetry() {
        assertThatThrownBy(() -> executor.execute(account, key, "RESERVE", new Req("vip", 2), 201,
                Res.class, () -> { throw new IllegalStateException("sold out"); }))
                .isInstanceOf(IllegalStateException.class);

        IdempotentResponse<Res> retry = call("RESERVE", new Req("vip", 2));

        assertThat(retry.replayed()).isFalse();
        assertThat(runs).hasValue(1);
    }

    @Test
    void shouldAnswerInProgressWhileAnotherRequestIsRunning() throws Exception {
        Req request = new Req("vip", 2);
        store.insertInProgress(account, key, "RESERVE", hashOf(request));

        assertThatThrownBy(() -> call("RESERVE", request))
                .isInstanceOf(IdempotencyKeyInUseException.class);
        assertThat(runs).hasValue(0);
    }

    @Test
    void shouldTakeOverAnAbandonedKey() throws Exception {
        Req request = new Req("vip", 2);
        store.insertInProgress(account, key, "RESERVE", hashOf(request));
        jdbc.update("UPDATE idempotency_key SET created_at = now() - interval '120 seconds' "
                + "WHERE account_id = ? AND key = ?", account, key);

        IdempotentResponse<Res> response = call("RESERVE", request);

        assertThat(response.replayed()).isFalse();
        assertThat(runs).hasValue(1);
    }

    @Test
    void shouldStoreAResponseWithoutBody() {
        executor.execute(account, key, "CANCEL", new Req("x", 1), 204, Void.class, () -> null);

        IdempotentResponse<Void> replay = executor.execute(account, key, "CANCEL", new Req("x", 1),
                204, Void.class, () -> { throw new AssertionError("must not run again"); });

        assertThat(replay.replayed()).isTrue();
        assertThat(replay.body()).isNull();
        assertThat(replay.status()).isEqualTo(204);
    }

    private byte[] hashOf(Object request) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(request));
    }
}