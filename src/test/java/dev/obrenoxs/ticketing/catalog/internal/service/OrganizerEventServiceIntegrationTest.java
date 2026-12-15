package dev.obrenoxs.ticketing.catalog.internal.service;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.catalog.internal.domain.Event;
import dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus;
import dev.obrenoxs.ticketing.catalog.internal.domain.Lot;
import dev.obrenoxs.ticketing.catalog.internal.dto.EventRequest;
import dev.obrenoxs.ticketing.catalog.internal.dto.EventResponse;
import dev.obrenoxs.ticketing.catalog.internal.dto.LotRequest;
import dev.obrenoxs.ticketing.catalog.internal.repository.CatalogTestData;
import dev.obrenoxs.ticketing.catalog.internal.repository.EventRepository;
import dev.obrenoxs.ticketing.catalog.internal.repository.LotRepository;
import dev.obrenoxs.ticketing.platform.api.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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

    @Autowired
    LotRepository lots;

    @Autowired
    OrganizerLotService lotService;

    private EventRequest request(short categoryId, int cityId) {
        return new EventRequest("Rock em Botucatu", "Festival de rock", null, categoryId, cityId,
                "Arena Botucatu", "Av. Central, 100", Instant.parse("2027-03-20T22:00:00Z"));
    }

    private EventRequest update(String name, String description, Instant startsAt) {
        return new EventRequest(name, description, null, (short) 1, 3507506,
                "Arena Botucatu", "Av. Central, 100", startsAt);
    }

    private UUID publishedEvent(UUID organizerId) {
        UUID id = service.createDraft(organizerId, request((short) 1, 3507506)).id();
        jdbc.update("update event set status = 'PUBLISHED' where id = ?", id);
        return id;
    }

    private UUID eventStartingInDays(UUID organizerId, long days) {
        EventRequest request = new EventRequest("Rock em Botucatu", "Festival", null, (short) 1, 3507506,
                "Arena Botucatu", "Av. Central, 100", Instant.now().plus(days, ChronoUnit.DAYS));
        return service.createDraft(organizerId, request).id();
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

    @Test
    void shouldEditEveryFieldOfADraft() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID id = service.createDraft(organizerId, request((short) 1, 3507506)).id();

        EventResponse response = service.update(organizerId, id,
                update("Jazz em Botucatu", "Nova", Instant.parse("2027-05-01T22:00:00Z")));

        assertThat(response.name()).isEqualTo("Jazz em Botucatu");
        assertThat(events.findById(id).orElseThrow().getNormalizedName()).isEqualTo("jazz em botucatu");
    }

    @Test
    void shouldEditDateOfPublishedEventWithoutSales() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID id = publishedEvent(organizerId);

        EventResponse response = service.update(organizerId, id,
                update("Rock em Botucatu", "Festival de rock", Instant.parse("2027-06-01T22:00:00Z")));

        assertThat(response.startsAt()).isEqualTo(Instant.parse("2027-06-01T22:00:00Z"));
    }

    @Test
    void shouldAllowOnlyDescriptionAfterFirstSale() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID id = publishedEvent(organizerId);
        jdbc.update("update event set first_sale_at = now() where id = ?", id);

        EventResponse ok = service.update(organizerId, id,
                update("Rock em Botucatu", "Descrição nova", Instant.parse("2027-03-20T22:00:00Z")));
        assertThat(ok.description()).isEqualTo("Descrição nova");

        assertThatThrownBy(() -> service.update(organizerId, id,
                update("Outro nome", "Descrição nova", Instant.parse("2027-03-20T22:00:00Z"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("locked");
    }

    @Test
    void shouldRejectDateBeforeALotSalesEnd() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID id = publishedEvent(organizerId);
        Lot lot = Lot.createDraft(UUID.randomUUID(), id, "Lote 1", 5000, 100, Instant.now());
        lots.save(lot);
        jdbc.update("""
            update lot set status = 'PUBLISHED',
              sales_start_at = '2027-01-01T00:00:00Z', sales_end_at = '2027-03-10T00:00:00Z'
            where id = ?""", lot.getId());

        assertThatThrownBy(() -> service.update(organizerId, id,
                update("Rock em Botucatu", "Festival de rock", Instant.parse("2027-03-01T22:00:00Z"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("beyond");
    }

    @Test
    void shouldHideEventOfAnotherOrganizer() {
        UUID owner = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID other = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID id = service.createDraft(owner, request((short) 1, 3507506)).id();

        assertThatThrownBy(() -> service.update(other, id,
                update("Rock em Botucatu", "x", Instant.parse("2027-03-20T22:00:00Z"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("not found");
    }

    @Test
    void shouldRejectEditOfCanceledEvent() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID id = service.createDraft(organizerId, request((short) 1, 3507506)).id();
        jdbc.update("update event set status = 'CANCELED' where id = ?", id);

        assertThatThrownBy(() -> service.update(organizerId, id,
                update("Rock em Botucatu", "x", Instant.parse("2027-03-20T22:00:00Z"))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Canceled");
    }

    @Test
    void shouldPublishEventWithAtLeastOneLot() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID eventId = eventStartingInDays(organizerId, 60);
        lotService.createDraft(organizerId, eventId, new LotRequest("Lote 1", 5000, 100));

        EventResponse published = service.publish(organizerId, eventId);

        assertThat(published.status()).isEqualTo(EventStatus.PUBLISHED);
    }

    @Test
    void shouldRejectPublishWithoutLots() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID eventId = eventStartingInDays(organizerId, 60);

        assertThatThrownBy(() -> service.publish(organizerId, eventId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("lot");
    }

    @Test
    void shouldRejectPublishWhenOnlyLotIsCanceled() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID eventId = eventStartingInDays(organizerId, 60);
        UUID lotId = lotService.createDraft(organizerId, eventId, new LotRequest("Lote 1", 5000, 100)).id();
        jdbc.update("""
        update lot set status = 'CANCELED',
          sales_start_at = '2026-01-01T00:00:00Z', sales_end_at = '2026-02-01T00:00:00Z'
        where id = ?""", lotId);

        assertThatThrownBy(() -> service.publish(organizerId, eventId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("lot");
    }

    @Test
    void shouldRejectPublishWhenDateIsInThePast() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID eventId = eventStartingInDays(organizerId, -5);
        lotService.createDraft(organizerId, eventId, new LotRequest("Lote 1", 5000, 100));

        assertThatThrownBy(() -> service.publish(organizerId, eventId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("future");
    }

    @Test
    void shouldRejectPublishingTwice() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID eventId = eventStartingInDays(organizerId, 60);
        lotService.createDraft(organizerId, eventId, new LotRequest("Lote 1", 5000, 100));
        service.publish(organizerId, eventId);

        assertThatThrownBy(() -> service.publish(organizerId, eventId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("draft");
    }

    @Test
    void shouldRejectPublishFromAnOrganizerThatIsNotApproved() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID eventId = eventStartingInDays(organizerId, 60);
        lotService.createDraft(organizerId, eventId, new LotRequest("Lote 1", 5000, 100));
        jdbc.update("""
            update organizer_profile set status = 'PENDING', decided_by = null, decided_at = null
            where account_id = ?""", organizerId);

        assertThatThrownBy(() -> service.publish(organizerId, eventId))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void shouldHideEventOfAnotherOrganizerOnPublish() {
        UUID owner = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID other = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID eventId = eventStartingInDays(owner, 60);
        lotService.createDraft(owner, eventId, new LotRequest("Lote 1", 5000, 100));

        assertThatThrownBy(() -> service.publish(other, eventId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("not found");
    }
}
