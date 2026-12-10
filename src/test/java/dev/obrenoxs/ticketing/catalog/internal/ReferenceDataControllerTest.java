package dev.obrenoxs.ticketing.catalog.internal;

import dev.obrenoxs.ticketing.catalog.internal.controller.ReferenceDataController;
import dev.obrenoxs.ticketing.catalog.internal.dto.CityResponse;
import dev.obrenoxs.ticketing.catalog.internal.dto.StateResponse;
import dev.obrenoxs.ticketing.catalog.internal.service.ReferenceDataService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReferenceDataControllerTest {

    private final ReferenceDataService service = mock(ReferenceDataService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new ReferenceDataController(service))
            .build();

    @Test
    void shouldReturnStatesAsJson() throws Exception {
        when(service.listStates()).thenReturn(List.of(new StateResponse((short) 35, "SP", "São Paulo")));

        mvc.perform(get("/reference/states"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(35))
                .andExpect(jsonPath("$[0].abbreviation").value("SP"))
                .andExpect(jsonPath("$[0].name").value("São Paulo"));
    }

    @Test
    void shouldReturnCitiesAsJson() throws Exception {
        when(service.listCities((short) 35)).thenReturn(List.of(new CityResponse(3507506, "Botucatu")));

        mvc.perform(get("/reference/states/35/cities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(3507506))
                .andExpect(jsonPath("$[0].name").value("Botucatu"));
    }
}
