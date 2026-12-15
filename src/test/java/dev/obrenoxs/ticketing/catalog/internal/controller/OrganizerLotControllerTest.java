package dev.obrenoxs.ticketing.catalog.internal.controller;

import dev.obrenoxs.ticketing.auth.api.AccountRole;
import dev.obrenoxs.ticketing.auth.api.CurrentAccount;
import dev.obrenoxs.ticketing.auth.api.CurrentAccountProvider;
import dev.obrenoxs.ticketing.catalog.internal.domain.LotStatus;
import dev.obrenoxs.ticketing.catalog.internal.dto.LotResponse;
import dev.obrenoxs.ticketing.catalog.internal.service.OrganizerLotService;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentExecutor;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OrganizerLotControllerTest {

    private static final String KEY = "0b1f5e3a-7c1d-4a8e-9a55-3d2f6c1e8b10";
    private static final String BODY = """
            {"name":"Lote 1","priceCents":5000,"totalQuantity":100}
            """;

    private final OrganizerLotService service = mock(OrganizerLotService.class);
    private final IdempotentExecutor executor = mock(IdempotentExecutor.class);
    private final CurrentAccountProvider currentAccount = mock(CurrentAccountProvider.class);
    private final UUID organizerId = UUID.randomUUID();
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new OrganizerLotController(service, executor, currentAccount))
            .build();

    private LotResponse lotResponse(UUID eventId) {
        return new LotResponse(UUID.randomUUID(), eventId, "Lote 1", 5000, 100, 0, 0,
                null, null, LotStatus.DRAFT);
    }

    @Test
    void shouldReturn201WhenCreatingALot() throws Exception {
        UUID eventId = UUID.randomUUID();
        when(currentAccount.require()).thenReturn(new CurrentAccount(organizerId, AccountRole.ORGANIZER));
        when(executor.execute(eq(organizerId), eq(UUID.fromString(KEY)), eq("CREATE_LOT:" + eventId),
                any(), eq(201), eq(LotResponse.class), any()))
                .thenReturn(new IdempotentResponse<>(201, lotResponse(eventId), false));

        mvc.perform(post("/organizer/events/" + eventId + "/lots")
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void shouldReturn400WhenPriceIsZero() throws Exception {
        mvc.perform(post("/organizer/events/" + UUID.randomUUID() + "/lots")
                        .header("Idempotency-Key", KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY.replace("5000", "0")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturn200WhenEditingALot() throws Exception {
        UUID lotId = UUID.randomUUID();
        when(currentAccount.require()).thenReturn(new CurrentAccount(organizerId, AccountRole.ORGANIZER));
        when(service.update(eq(organizerId), eq(lotId), any())).thenReturn(lotResponse(UUID.randomUUID()));

        mvc.perform(put("/organizer/lots/" + lotId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(100));
    }
    
    @Test
    void shouldReturn200WhenPublishingALot() throws Exception {
        UUID lotId = UUID.randomUUID();
        when(currentAccount.require()).thenReturn(new CurrentAccount(organizerId, AccountRole.ORGANIZER));
        when(service.publish(eq(organizerId), eq(lotId), any())).thenReturn(lotResponse(UUID.randomUUID()));

        mvc.perform(post("/organizer/lots/" + lotId + "/publish")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"salesEndAt\":\"2027-02-01T00:00:00Z\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void shouldReturn400WhenSalesEndIsMissing() throws Exception {
        mvc.perform(post("/organizer/lots/" + UUID.randomUUID() + "/publish")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }
}
