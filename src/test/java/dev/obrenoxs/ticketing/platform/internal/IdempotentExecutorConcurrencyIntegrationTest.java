package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotencyKeyInUseException;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentExecutor;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentResponse;
import dev.obrenoxs.ticketing.platform.internal.idempotency.IdempotencyKeyStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotentExecutorConcurrencyIntegrationTest extends AbstractIntegrationTest {

    private static final int THREADS = 20;

    record Req(String name, int quantity) {}
    record Res(String id) {}

    @Autowired IdempotentExecutor executor;
    @Autowired
    IdempotencyKeyStore store;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;

    private UUID account;
    private final AtomicInteger runs = new AtomicInteger();

    @BeforeEach
    void setUp() {
        account = PlatformTestData.newAccount(jdbc);
        runs.set(0);
    }

    @Test
    void shouldRunOnlyOnceWhenManyRequestsShareANewKey() throws Exception {
        UUID key = UUID.randomUUID();

        List<Object> results = concurrently(i -> call(key, new Req("vip", 2)));

        assertRanExactlyOnce(results);
    }

    @Test
    void shouldLetOnlyOneRequestTakeOverAnAbandonedKey() throws Exception {
        UUID key = UUID.randomUUID();
        Req request = new Req("vip", 2);
        store.insertInProgress(account, key, "RESERVE", hashOf(request));
        jdbc.update("UPDATE idempotency_key SET created_at = now() - interval '120 seconds' "
                + "WHERE account_id = ? AND key = ?", account, key);

        List<Object> results = concurrently(i -> call(key, request));

        assertRanExactlyOnce(results);
    }

    @Test
    void shouldRunEveryRequestThatUsesADifferentKey() throws Exception {
        List<Object> results = concurrently(i -> call(UUID.randomUUID(), new Req("vip", 2)));

        assertThat(runs).hasValue(THREADS);
        assertThat(results).allSatisfy(r ->
                assertThat(r).isInstanceOfSatisfying(IdempotentResponse.class,
                        resp -> assertThat(resp.replayed()).isFalse()));
    }

    private IdempotentResponse<Res> call(UUID key, Req request) {
        return executor.execute(account, key, "RESERVE", request, 201, Res.class, () -> {
            pause(500);
            return new Res("run-" + runs.incrementAndGet());
        });
    }

    private void assertRanExactlyOnce(List<Object> results) {
        long executed = results.stream()
                .filter(r -> r instanceof IdempotentResponse<?> resp && !resp.replayed()).count();
        long replayed = results.stream()
                .filter(r -> r instanceof IdempotentResponse<?> resp && resp.replayed()).count();
        long inProgress = results.stream()
                .filter(r -> r instanceof IdempotencyKeyInUseException).count();

        assertThat(runs).hasValue(1);
        assertThat(executed).isEqualTo(1);
        assertThat(executed + replayed + inProgress).isEqualTo(THREADS);
        assertThat(results).filteredOn(r -> r instanceof IdempotentResponse<?> resp && resp.replayed())
                .allSatisfy(r -> assertThat(((IdempotentResponse<?>) r).body()).isEqualTo(new Res("run-1")));
    }

    private List<Object> concurrently(IntFunction<IdempotentResponse<Res>> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Object>> futures = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            int index = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                try {
                    return task.apply(index);
                } catch (RuntimeException e) {
                    return e;
                }
            }));
        }
        ready.await();
        go.countDown();
        List<Object> results = new ArrayList<>();
        for (Future<Object> future : futures) {
            results.add(future.get(30, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return results;
    }

    private byte[] hashOf(Object request) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(request));
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}