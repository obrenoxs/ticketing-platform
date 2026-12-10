package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotencyKeyHeader;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentExecutor;
import dev.obrenoxs.ticketing.platform.internal.idempotency.IdempotencyKeyStore;
import dev.obrenoxs.ticketing.platform.internal.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import tools.jackson.databind.json.JsonMapper;

import java.security.MessageDigest;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IdempotencyHttpIntegrationTest extends AbstractIntegrationTest {

    record Req(String name, int quantity) {}
    record Res(String id) {}


    @Controller
    @RequestMapping("/test/idempotent")
    static class FakeController {

        final AtomicInteger runs = new AtomicInteger();
        private final IdempotentExecutor executor;

        FakeController(IdempotentExecutor executor) {
            this.executor = executor;
        }

        @PostMapping
        ResponseEntity<Res> create(
                @RequestHeader(name = IdempotencyKeyHeader.NAME, required = false) String rawKey,
                @RequestHeader("X-Test-Account") UUID account,
                @RequestBody Req request) {
            UUID key = IdempotencyKeyHeader.parse(rawKey);
            return executor.execute(account, key, "TEST_CREATE", request, 201, Res.class,
                    () -> new Res("run-" + runs.incrementAndGet())).toResponseEntity();
        }
    }

    @Autowired IdempotentExecutor executor;
    @Autowired
    IdempotencyKeyStore store;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;

    private FakeController controller;
    private MockMvc mvc;
    private UUID account;

    @BeforeEach
    void setUp() {
        controller = new FakeController(executor);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        account = PlatformTestData.newAccount(jdbc);
    }

    private ResultActions send(String idempotencyKey, Req body) throws Exception {
        var request = post("/test/idempotent")
                .header("X-Test-Account", account.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));
        if (idempotencyKey != null) {
            request.header(IdempotencyKeyHeader.NAME, idempotencyKey);
        }
        return mvc.perform(request);
    }

    @Test
    void shouldRunOnceAndReplayOnTheSecondCall() throws Exception {
        String key = UUID.randomUUID().toString();
        Req body = new Req("vip", 2);

        send(key, body).andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.id").value("run-1"));

        send(key, body).andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value("run-1"));

        assertThat(controller.runs).hasValue(1);
    }

    @Test
    void shouldRejectARequestWithoutTheHeader() throws Exception {
        send(null, new Req("vip", 2)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
    }

    @Test
    void shouldRejectAKeyThatIsNotAUuid() throws Exception {
        send("not-a-uuid", new Req("vip", 2)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_INVALID"));
    }

    @Test
    void shouldAnswer422WhenTheKeyIsReusedWithAnotherBody() throws Exception {
        String key = UUID.randomUUID().toString();
        send(key, new Req("vip", 2)).andExpect(status().isCreated());

        send(key, new Req("vip", 3)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void shouldAnswer409WhileTheSameRequestIsInProgress() throws Exception {
        UUID key = UUID.randomUUID();
        Req body = new Req("vip", 2);
        store.insertInProgress(account, key, "TEST_CREATE", hashOf(body));

        send(key.toString(), body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_REQUEST_IN_PROGRESS"));
        assertThat(controller.runs).hasValue(0);
    }

    private byte[] hashOf(Object request) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(request));
    }
}