package dev.obrenoxs.ticketing.catalog.internal.repository;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.catalog.internal.domain.Event;
import dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus;
import dev.obrenoxs.ticketing.platform.internal.PlatformTestData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EventRepositoryIntegrationTest extends AbstractIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");
    private static final Instant STARTS_AT = Instant.parse("2027-03-20T22:00:00Z");

    @Autowired
    EventRepository repository;

    @Autowired
    JdbcTemplate jdbc;

    private UUID newOrganizer() {
        UUID accountId = PlatformTestData.newAccount(jdbc);
        jdbc.update("""
                INSERT INTO organizer_profile (account_id, public_name, status, created_at)
                VALUES (?, 'Organizer', 'APPROVED', now())
                """, accountId);
        return accountId;
    }

    private Event newDraft(UUID organizerId) {
        return Event.createDraft(UUID.randomUUID(), organizerId, "Rock em Botucatu", "rock em botucatu",
                "Festival de rock", null, (short) 1, 3507506,
                "Arena Botucatu", "Av. Central, 100", STARTS_AT, NOW);
    }

    @Test
    void shouldPersistAndReloadDraftEvent() {
        UUID organizerId = newOrganizer();
        Event saved = repository.save(newDraft(organizerId));

        Event loaded = repository.findById(saved.getId()).orElseThrow();

        assertThat(loaded.getOrganizerId()).isEqualTo(organizerId);
        assertThat(loaded.getName()).isEqualTo("Rock em Botucatu");
        assertThat(loaded.getNormalizedName()).isEqualTo("rock em botucatu");
        assertThat(loaded.getCategoryId()).isEqualTo((short) 1);
        assertThat(loaded.getCityId()).isEqualTo(3507506);
        assertThat(loaded.getStartsAt()).isEqualTo(STARTS_AT);
        assertThat(loaded.getStatus()).isEqualTo(EventStatus.DRAFT);
        assertThat(loaded.getFirstSaleAt()).isNull();
    }

    @Test
    void shouldFindEventOnlyForItsOwner() {
        UUID owner = newOrganizer();
        UUID other = newOrganizer();
        Event saved = repository.save(newDraft(owner));

        assertThat(repository.findByIdAndOrganizerId(saved.getId(), owner)).isPresent();
        assertThat(repository.findByIdAndOrganizerId(saved.getId(), other)).isEmpty();
    }

    @Test
    void shouldReadFirstSaleAtWrittenOutsideCatalog() {
        Event saved = repository.save(newDraft(newOrganizer()));

        jdbc.update("UPDATE event SET first_sale_at = now() WHERE id = ?", saved.getId());

        assertThat(repository.findById(saved.getId()).orElseThrow().getFirstSaleAt()).isNotNull();
    }
}
