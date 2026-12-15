package dev.obrenoxs.ticketing.catalog.internal;

import com.jayway.jsonpath.JsonPath;
import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.auth.internal.TestCpfs;
import dev.obrenoxs.ticketing.auth.internal.service.EmailVerificationNotifier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class OrganizerJourneyIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "password-123";
    private static final String ORGANIZER_FIELDS =
            ",\"accountType\":\"ORGANIZER\",\"organizerName\":\"Produtora Teste\"";
    private static final String EVENT = """
            {"name":"Rock em Botucatu","description":"Festival","categoryId":1,"cityId":3507506,
             "venueName":"Arena Botucatu","venueAddress":"Av. Central, 100","startsAt":"2027-03-20T22:00:00Z"}
            """;
    private static final String LOT = """
            {"name":"Lote 1","priceCents":5000,"totalQuantity":100}
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    EmailVerificationNotifier notifier;

    @Autowired
    JdbcTemplate jdbc;

    private String lastEmail;

    private String registerAndLogin(String extraFields) throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        lastEmail = email;
        mvc.perform(post("/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Ana","email":"%s","password":"%s","cpf":"%s"%s}
                                """.formatted(email, PASSWORD, TestCpfs.random(), extraFields)))
                .andExpect(status().isAccepted());

        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(notifier).send(eq(email), any(), link.capture());
        String token = link.getValue().substring(link.getValue().indexOf("token=") + 6);
        mvc.perform(get("/auth/verify-email").param("token", token)).andExpect(status().isOk());

        String login = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, PASSWORD)))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(login, "$.accessToken");
    }

    private String bearer(String accessToken) {
        return "Bearer " + accessToken;
    }

    private String eventJson(Instant startsAt) {
        return """
            {"name":"Rock em Botucatu","description":"Festival","categoryId":1,"cityId":3507506,
             "venueName":"Arena Botucatu","venueAddress":"Av. Central, 100","startsAt":"%s"}
            """.formatted(startsAt);
    }

    private void approveOrganizer(String email) {
        jdbc.update("""
            update organizer_profile set status = 'APPROVED', decided_by = account_id, decided_at = now()
            where account_id = (select id from account where email = ?)""", email);
    }

    @Test
    void shouldRunTheOrganizerFlowThroughTheRealSecurity() throws Exception {
        String access = registerAndLogin(ORGANIZER_FIELDS);
        String key = UUID.randomUUID().toString();

        String created = mvc.perform(post("/organizer/events")
                        .header("Authorization", bearer(access))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(EVENT))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString();
        String eventId = JsonPath.read(created, "$.id");

        mvc.perform(post("/organizer/events")
                        .header("Authorization", bearer(access))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(EVENT))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(eventId));

        mvc.perform(put("/organizer/events/" + eventId)
                        .header("Authorization", bearer(access))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(EVENT.replace("Festival", "Festival de rock")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Festival de rock"));

        String lot = mvc.perform(post("/organizer/events/" + eventId + "/lots")
                        .header("Authorization", bearer(access))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(LOT))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString();
        String lotId = JsonPath.read(lot, "$.id");

        mvc.perform(put("/organizer/lots/" + lotId)
                        .header("Authorization", bearer(access))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(LOT.replace("100", "150")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(150));
    }

    @Test
    void shouldRejectBuyerAndAnonymousOnOrganizerRoutes() throws Exception {
        String buyer = registerAndLogin("");

        mvc.perform(post("/organizer/events")
                        .header("Authorization", bearer(buyer))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(EVENT))
                .andExpect(status().isForbidden());

        mvc.perform(post("/organizer/events")
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(EVENT))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldHideEventAndLotOfAnotherOrganizer() throws Exception {
        String owner = registerAndLogin(ORGANIZER_FIELDS);
        String intruder = registerAndLogin(ORGANIZER_FIELDS);

        String created = mvc.perform(post("/organizer/events")
                        .header("Authorization", bearer(owner))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(EVENT))
                .andReturn().getResponse().getContentAsString();
        String eventId = JsonPath.read(created, "$.id");

        mvc.perform(put("/organizer/events/" + eventId)
                        .header("Authorization", bearer(intruder))
                        .contentType(MediaType.APPLICATION_JSON).content(EVENT))
                .andExpect(status().isNotFound());

        mvc.perform(post("/organizer/events/" + eventId + "/lots")
                        .header("Authorization", bearer(intruder))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(LOT))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldPublishLotAndEventThroughTheRealSecurity() throws Exception {
        String access = registerAndLogin(ORGANIZER_FIELDS);
        approveOrganizer(lastEmail);
        Instant eventStart = Instant.now().plus(60, ChronoUnit.DAYS);

        String created = mvc.perform(post("/organizer/events")
                        .header("Authorization", bearer(access))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(eventJson(eventStart)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String eventId = JsonPath.read(created, "$.id");

        mvc.perform(post("/organizer/events/" + eventId + "/publish")
                        .header("Authorization", bearer(access)))
                .andExpect(status().isConflict());

        String lot = mvc.perform(post("/organizer/events/" + eventId + "/lots")
                        .header("Authorization", bearer(access))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(LOT))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String lotId = JsonPath.read(lot, "$.id");

        mvc.perform(post("/organizer/lots/" + lotId + "/publish")
                        .header("Authorization", bearer(access))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"salesEndAt\":\"%s\"}".formatted(Instant.now().plus(30, ChronoUnit.DAYS))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mvc.perform(post("/organizer/events/" + eventId + "/publish")
                        .header("Authorization", bearer(access)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mvc.perform(post("/organizer/events/" + eventId + "/publish")
                        .header("Authorization", bearer(access)))
                .andExpect(status().isConflict());

        mvc.perform(put("/organizer/events/" + eventId)
                        .header("Authorization", bearer(access))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(Instant.now().plus(10, ChronoUnit.DAYS))))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldRefuseToPublishWhileTheOrganizerIsPending() throws Exception {
        String access = registerAndLogin(ORGANIZER_FIELDS);

        String created = mvc.perform(post("/organizer/events")
                        .header("Authorization", bearer(access))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventJson(Instant.now().plus(60, ChronoUnit.DAYS))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String eventId = JsonPath.read(created, "$.id");

        mvc.perform(post("/organizer/events/" + eventId + "/publish")
                        .header("Authorization", bearer(access)))
                .andExpect(status().is4xxClientError());
    }
}
