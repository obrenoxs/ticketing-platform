package dev.obrenoxs.ticketing.catalog.internal.controller;

import dev.obrenoxs.ticketing.auth.api.AccountRole;
import dev.obrenoxs.ticketing.auth.api.CurrentAccount;
import dev.obrenoxs.ticketing.auth.api.CurrentAccountProvider;
import dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus;
import dev.obrenoxs.ticketing.catalog.internal.dto.EventResponse;
import dev.obrenoxs.ticketing.catalog.internal.service.OrganizerEventService;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentExecutor;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OrganizerEventControllerTest {

    private static final String KEY = "0b1f5e3a-7c1d-4a8e-9a55-3d2f6c1e8b10";
    private static final String BODY = """
            {"name":"Rock em Botucatu","description":"Festival","categoryId":1,"cityId":3507506,
             "venueName":"Arena Botucatu","venueAddress":"Av. Central, 100","startsAt":"2027-03-20T22:00:00Z"}
            """;

    private final OrganizerEventService service = mock(OrganizerEventService.class);
    private final IdempotentExecutor executor = mock(IdempotentExecutor.class);
    private final CurrentAccountProvider currentAccount = mock(CurrentAccountProvider.class);
    private final UUID organizerId = UUID.randomUUID();
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new OrganizerEventController(service, executor, currentAccount))
            .build();

    @Test
    void shouldReturn201WithTheCreatedEvent() throws Exception {
        when(currentAccount.require()).thenReturn(new CurrentAccount(organizerId, AccountRole.ORGANIZER));
        EventResponse created = new EventResponse(UUID.randomUUID(), "Rock em Botucatu", "Festival", null,
                (short) 1, 3507506, "Arena Botucatu", "Av. Central, 100",
                Instant.parse("2027-03-20T22:00:00Z"), EventStatus.DRAFT);
        when(executor.execute(eq(organizerId), eq(UUID.fromString(KEY)), eq("CREATE_EVENT"), any(),
                eq(201), eq(EventResponse.class), any()))
                .thenReturn(new IdempotentResponse<>(201, created, false));

        mvc.perform(post("/organizer/events")
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.name").value("Rock em Botucatu"))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void shouldReturn400WhenNameIsBlank() throws Exception {
        mvc.perform(post("/organizer/events")
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("Rock em Botucatu", "")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturn200OnUpdate() throws Exception {
        UUID eventId = UUID.randomUUID();
        when(currentAccount.require()).thenReturn(new CurrentAccount(organizerId, AccountRole.ORGANIZER));
        when(service.update(eq(organizerId), eq(eventId), any())).thenReturn(new EventResponse(eventId,
                "Rock em Botucatu", "Festival", null, (short) 1, 3507506, "Arena Botucatu",
                "Av. Central, 100", Instant.parse("2027-03-20T22:00:00Z"), EventStatus.DRAFT));

        mvc.perform(put("/organizer/events/" + eventId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(eventId.toString()));
    }

    @Test
    void shouldReturn400OnUpdateWhenNameIsBlank() throws Exception {
        mvc.perform(put("/organizer/events/" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("Rock em Botucatu", "")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturn200WhenPublishing() throws Exception {
        UUID eventId = UUID.randomUUID();
        when(currentAccount.require()).thenReturn(new CurrentAccount(organizerId, AccountRole.ORGANIZER));
        when(service.publish(organizerId, eventId)).thenReturn(new EventResponse(eventId, "Rock em Botucatu",
                "Festival", null, (short) 1, 3507506, "Arena Botucatu", "Av. Central, 100",
                Instant.parse("2027-03-20T22:00:00Z"), EventStatus.PUBLISHED));

        mvc.perform(post("/organizer/events/" + eventId + "/publish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }
}
