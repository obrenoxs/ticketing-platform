package dev.obrenoxs.ticketing.catalog.internal.service;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.catalog.internal.domain.Event;
import dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus;
import dev.obrenoxs.ticketing.catalog.internal.dto.CreateEventRequest;
import dev.obrenoxs.ticketing.catalog.internal.dto.EventResponse;
import dev.obrenoxs.ticketing.catalog.internal.repository.CatalogTestData;
import dev.obrenoxs.ticketing.catalog.internal.repository.EventRepository;
import dev.obrenoxs.ticketing.platform.api.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrganizerEventServiceIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    OrganizerEventService service;

    @Autowired
    EventRepository events;

    @Autowired
    JdbcTemplate jdbc;

    private CreateEventRequest request(short categoryId, int cityId) {
        return new CreateEventRequest("Rock em Botucatu", "Festival de rock", null, categoryId, cityId,
                "Arena Botucatu", "Av. Central, 100", Instant.parse("2027-03-20T22:00:00Z"));
    }

    @Test
    void shouldCreateDraftEventOwnedByTheOrganizer() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);

        EventResponse response = service.createDraft(organizerId, request((short) 1, 3507506));

        assertThat(response.status()).isEqualTo(EventStatus.DRAFT);
        Event saved = events.findById(response.id()).orElseThrow();
        assertThat(saved.getOrganizerId()).isEqualTo(organizerId);
        assertThat(saved.getNormalizedName()).isEqualTo("rock em botucatu");
    }

    @Test
    void shouldRejectUnknownCategory() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);

        assertThatThrownBy(() -> service.createDraft(organizerId, request((short) 9999, 3507506)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Category");
    }

    @Test
    void shouldRejectUnknownCity() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);

        assertThatThrownBy(() -> service.createDraft(organizerId, request((short) 1, 1200000)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("City");
    }
}
