package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.api.config.AppProperties;
import dev.obrenoxs.ticketing.platform.api.outbox.Outbox;
import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskHandler;
import dev.obrenoxs.ticketing.platform.api.outbox.OutboxTaskType;
import dev.obrenoxs.ticketing.platform.internal.outbox.OutboxExecutor;
import dev.obrenoxs.ticketing.platform.internal.outbox.OutboxTaskStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;

class OutboxConcurrencyIntegrationTest extends AbstractIntegrationTest {

    static class CountingHandler implements OutboxTaskHandler {
        final Map<UUID, AtomicInteger> calls = new ConcurrentHashMap<>();
        private final boolean alwaysFail;
        private final boolean failFirstCall;

        private CountingHandler(boolean alwaysFail, boolean failFirstCall) {
            this.alwaysFail = alwaysFail;
            this.failFirstCall = failFirstCall;
        }

        static CountingHandler succeeding() {
            return new CountingHandler(false, false);
        }

        static CountingHandler failingOnFirstCall() {
            return new CountingHandler(false, true);
        }

        static CountingHandler alwaysFailing() {
            return new CountingHandler(true, false);
        }

        int callsFor(UUID reference) {
            AtomicInteger counter = calls.get(reference);
            return counter == null ? 0 : counter.get();
        }

        @Override
        public OutboxTaskType type() {
            return OutboxTaskType.ISSUE_INVOICE;
        }

        @Override
        public void handle(UUID referenceId) {
            int call = calls.computeIfAbsent(referenceId, k -> new AtomicInteger()).incrementAndGet();
            pause(5);
            if (alwaysFail || (failFirstCall && call == 1)) {
                throw new IllegalStateException("provider down");
            }
        }
    }

    @Autowired
    OutboxTaskStore store;
    @Autowired Outbox outbox;
    @Autowired AppProperties props;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager txManager;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM outbox_task");
    }

    private OutboxExecutor executorWith(CountingHandler handler) {
        return new OutboxExecutor(store, List.of(handler), props);
    }

    private List<OutboxExecutor> executors(int count, CountingHandler handler) {
        List<OutboxExecutor> executors = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            executors.add(executorWith(handler));
        }
        return executors;
    }

    private UUID insertDueTask(UUID reference) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO outbox_task (id, type, reference_id, dedup_key, status, next_attempt_at)
                VALUES (?, 'ISSUE_INVOICE', ?, ?, 'PENDING', now() - interval '10 seconds')
                """, id, reference, "t-" + id);
        return id;
    }

    private List<UUID> insertDueTasks(int count) {
        List<UUID> references = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            UUID reference = UUID.randomUUID();
            insertDueTask(reference);
            references.add(reference);
        }
        return references;
    }

    private int count(String where) {
        return jdbc.queryForObject("SELECT count(*) FROM outbox_task WHERE " + where, Integer.class);
    }

    private void drain(List<OutboxExecutor> executors) throws Exception {
        inParallel(executors.size(), i -> {
            OutboxExecutor executor = executors.get(i);
            while (executor.processBatch(10) > 0) {
                // keep claiming until nothing is due
            }
            return null;
        });
    }

    private <T> List<T> inParallel(int threads, IntFunction<T> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            int index = i;
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return task.apply(index);
            }));
        }
        ready.await();
        go.countDown();
        List<T> results = new ArrayList<>();
        for (Future<T> future : futures) {
            results.add(future.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();
        return results;
    }

    @Test
    void shouldHandleEachTaskExactlyOnceWithManyConcurrentExecutors() throws Exception {
        List<UUID> references = insertDueTasks(100);
        CountingHandler handler = CountingHandler.succeeding();

        drain(executors(4, handler));

        assertThat(handler.calls).hasSize(100);
        assertThat(references).allSatisfy(reference -> assertThat(handler.callsFor(reference)).isEqualTo(1));
        assertThat(count("status = 'DONE'")).isEqualTo(100);
    }

    @Test
    void shouldLoseNoTaskWhenTheHandlerFailsOnceUnderConcurrency() throws Exception {
        List<UUID> references = insertDueTasks(40);
        CountingHandler handler = CountingHandler.failingOnFirstCall();
        List<OutboxExecutor> executors = executors(4, handler);

        for (int round = 0; round < 5 && count("status <> 'DONE'") > 0; round++) {
            jdbc.update("UPDATE outbox_task SET next_attempt_at = now() WHERE status = 'PENDING'");
            drain(executors);
        }

        assertThat(count("status = 'DONE'")).isEqualTo(40);
        assertThat(count("attempts = 1")).isEqualTo(40);
        assertThat(references).allSatisfy(reference -> assertThat(handler.callsFor(reference)).isEqualTo(2));
    }

    @Test
    void shouldRetryWithDoublingBackoffAndEndAsFailedAfterTheLastAttempt() {
        UUID reference = UUID.randomUUID();
        UUID id = insertDueTask(reference);
        CountingHandler handler = CountingHandler.alwaysFailing();
        OutboxExecutor executor = executorWith(handler);
        int maxAttempts = props.outbox().maxAttempts();
        long baseSeconds = props.outbox().backoffBase().toSeconds();

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            jdbc.update("UPDATE outbox_task SET next_attempt_at = now() WHERE id = ?", id);
            executor.processBatch(10);
            if (attempt < maxAttempts) {
                double expected = baseSeconds << (attempt - 1);
                assertThat(secondsUntilNextAttempt(id)).isBetween(expected - 5, expected);
            }
        }

        assertThat(count("id = '" + id + "' AND status = 'FAILED' AND attempts = " + maxAttempts)).isEqualTo(1);
        assertThat(handler.callsFor(reference)).isEqualTo(maxAttempts);
        jdbc.update("UPDATE outbox_task SET next_attempt_at = now() WHERE id = ?", id);
        assertThat(executor.processBatch(10)).isZero();
    }

    @Test
    void shouldCreateASingleTaskWhenManyThreadsEnqueueTheSameDedupKey() throws Exception {
        UUID reference = UUID.randomUUID();
        TransactionTemplate tx = new TransactionTemplate(txManager);

        List<Boolean> results = inParallel(20, i ->
                Boolean.TRUE.equals(tx.execute(status -> outbox.enqueue(OutboxTaskType.ISSUE_INVOICE, reference))));

        assertThat(results.stream().filter(created -> created).count()).isEqualTo(1);
        assertThat(count("reference_id = '" + reference + "'")).isEqualTo(1);
    }

    private double secondsUntilNextAttempt(UUID id) {
        return jdbc.queryForObject(
                "SELECT EXTRACT(EPOCH FROM (next_attempt_at - now())) FROM outbox_task WHERE id = ?",
                Double.class, id);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}