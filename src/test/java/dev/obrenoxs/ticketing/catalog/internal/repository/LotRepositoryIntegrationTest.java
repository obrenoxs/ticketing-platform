package dev.obrenoxs.ticketing.catalog.internal.repository;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.catalog.internal.domain.Event;
import dev.obrenoxs.ticketing.catalog.internal.domain.Lot;
import dev.obrenoxs.ticketing.catalog.internal.domain.LotStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class LotRepositoryIntegrationTest extends AbstractIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");
    private static final Instant STARTS_AT = Instant.parse("2027-03-20T22:00:00Z");

    @Autowired
    LotRepository lots;

    @Autowired
    EventRepository events;

    @Autowired
    JdbcTemplate jdbc;

    private UUID newEventId() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        Event event = Event.createDraft(UUID.randomUUID(), organizerId, "Rock em Botucatu",
                "rock em botucatu", null, null, (short) 1, 3507506,
                "Arena Botucatu", "Av. Central, 100", STARTS_AT, NOW);
        return events.save(event).getId();
    }

    @Test
    void shouldPersistAndReloadDraftLot() {
        UUID eventId = newEventId();
        Lot saved = lots.save(Lot.createDraft(UUID.randomUUID(), eventId, "Pista", 5000, 100, NOW));

        Lot loaded = lots.findById(saved.getId()).orElseThrow();

        assertThat(loaded.getEventId()).isEqualTo(eventId);
        assertThat(loaded.getName()).isEqualTo("Pista");
        assertThat(loaded.getPriceCents()).isEqualTo(5000);
        assertThat(loaded.getTotalQuantity()).isEqualTo(100);
        assertThat(loaded.getStatus()).isEqualTo(LotStatus.DRAFT);
        assertThat(loaded.getSalesStartAt()).isNull();
        assertThat(loaded.getSalesEndAt()).isNull();
        assertThat(loaded.getReservedQuantity()).isZero();
        assertThat(loaded.getSoldQuantity()).isZero();
    }

    @Test
    void shouldFindOnlyTheLotsOfTheGivenEvent() {
        UUID eventId = newEventId();
        lots.save(Lot.createDraft(UUID.randomUUID(), eventId, "Pista", 5000, 100, NOW));
        lots.save(Lot.createDraft(UUID.randomUUID(), eventId, "Camarote", 12000, 20, NOW));
        lots.save(Lot.createDraft(UUID.randomUUID(), newEventId(), "Outro evento", 3000, 10, NOW));

        assertThat(lots.findByEventId(eventId))
                .extracting(Lot::getName)
                .containsExactlyInAnyOrder("Pista", "Camarote");
    }

    @Test
    void shouldReadCountersWrittenBySales() {
        Lot saved = lots.save(Lot.createDraft(UUID.randomUUID(), newEventId(), "Pista", 5000, 100, NOW));

        jdbc.update("UPDATE lot SET reserved_quantity = 3, sold_quantity = 2 WHERE id = ?", saved.getId());

        Lot loaded = lots.findById(saved.getId()).orElseThrow();
        assertThat(loaded.getReservedQuantity()).isEqualTo(3);
        assertThat(loaded.getSoldQuantity()).isEqualTo(2);
    }
}
