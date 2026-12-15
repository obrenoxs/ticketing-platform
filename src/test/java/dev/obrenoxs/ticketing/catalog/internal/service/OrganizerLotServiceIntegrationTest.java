package dev.obrenoxs.ticketing.catalog.internal.service;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.catalog.internal.domain.LotStatus;
import dev.obrenoxs.ticketing.catalog.internal.dto.EventRequest;
import dev.obrenoxs.ticketing.catalog.internal.dto.LotRequest;
import dev.obrenoxs.ticketing.catalog.internal.dto.LotResponse;
import dev.obrenoxs.ticketing.catalog.internal.dto.PublishLotRequest;
import dev.obrenoxs.ticketing.catalog.internal.repository.CatalogTestData;
import dev.obrenoxs.ticketing.platform.api.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrganizerLotServiceIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    OrganizerLotService lotService;

    @Autowired
    OrganizerEventService eventService;

    @Autowired
    JdbcTemplate jdbc;

    private EventRequest eventRequest() {
        return new EventRequest("Rock em Botucatu", "Festival", null, (short) 1, 3507506,
                "Arena Botucatu", "Av. Central, 100", Instant.parse("2027-03-20T22:00:00Z"));
    }

    private LotRequest lotRequest(String name, int price, int quantity) {
        return new LotRequest(name, price, quantity);
    }

    private UUID newEvent(UUID organizerId) {
        return eventService.createDraft(organizerId, eventRequest()).id();
    }

    private void publishLot(UUID lotId) {
        jdbc.update("""
                update lot set status = 'PUBLISHED',
                  sales_start_at = '2027-01-01T00:00:00Z', sales_end_at = '2027-03-10T00:00:00Z'
                where id = ?""", lotId);
    }

    private UUID eventStartingInDays(UUID organizerId, long days) {
        EventRequest request = new EventRequest("Rock em Botucatu", "Festival", null, (short) 1, 3507506,
                "Arena Botucatu", "Av. Central, 100", Instant.now().plus(days, ChronoUnit.DAYS));
        return eventService.createDraft(organizerId, request).id();
    }

    private UUID draftLotInEventStartingIn(UUID organizerId, long days) {
        UUID eventId = eventStartingInDays(organizerId, days);
        return lotService.createDraft(organizerId, eventId, lotRequest("Lote 1", 5000, 100)).id();
    }

    @Test
    void shouldCreateDraftLotInDraftEvent() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID eventId = newEvent(organizerId);

        LotResponse lot = lotService.createDraft(organizerId, eventId, lotRequest("Lote 1", 5000, 100));

        assertThat(lot.status()).isEqualTo(LotStatus.DRAFT);
        assertThat(lot.salesStartAt()).isNull();
        assertThat(lot.reservedQuantity()).isZero();
    }

    @Test
    void shouldCreateLotInPublishedEvent() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID eventId = newEvent(organizerId);
        jdbc.update("update event set status = 'PUBLISHED' where id = ?", eventId);

        LotResponse lot = lotService.createDraft(organizerId, eventId, lotRequest("Lote 2", 8000, 50));

        assertThat(lot.status()).isEqualTo(LotStatus.DRAFT);
    }

    @Test
    void shouldRejectLotInCanceledEvent() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID eventId = newEvent(organizerId);
        jdbc.update("update event set status = 'CANCELED' where id = ?", eventId);

        assertThatThrownBy(() -> lotService.createDraft(organizerId, eventId, lotRequest("Lote", 5000, 10)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("canceled");
    }

    @Test
    void shouldEditEveryFieldOfADraftLot() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = lotService.createDraft(organizerId, newEvent(organizerId),
                lotRequest("Lote 1", 5000, 100)).id();

        LotResponse edited = lotService.update(organizerId, lotId, lotRequest("Lote VIP", 9000, 40));

        assertThat(edited.name()).isEqualTo("Lote VIP");
        assertThat(edited.priceCents()).isEqualTo(9000);
        assertThat(edited.totalQuantity()).isEqualTo(40);
    }

    @Test
    void shouldOnlyIncreaseQuantityOfAPublishedLot() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = lotService.createDraft(organizerId, newEvent(organizerId),
                lotRequest("Lote 1", 5000, 100)).id();
        publishLot(lotId);

        assertThat(lotService.update(organizerId, lotId, lotRequest("Lote 1", 5000, 150))
                .totalQuantity()).isEqualTo(150);
        assertThatThrownBy(() -> lotService.update(organizerId, lotId, lotRequest("Lote 1", 5000, 120)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("decrease");
        assertThatThrownBy(() -> lotService.update(organizerId, lotId, lotRequest("Lote 1", 6000, 150)))
                .isInstanceOf(BusinessException.class).hasMessageContaining("locked");
    }

    @Test
    void shouldNotTouchSalesCountersWhenEditingAfterSales() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = lotService.createDraft(organizerId, newEvent(organizerId),
                lotRequest("Lote 1", 5000, 100)).id();
        publishLot(lotId);
        jdbc.update("update lot set reserved_quantity = 3, sold_quantity = 2 where id = ?", lotId);

        LotResponse edited = lotService.update(organizerId, lotId, lotRequest("Lote 1", 5000, 200));

        assertThat(edited.totalQuantity()).isEqualTo(200);
        assertThat(edited.reservedQuantity()).isEqualTo(3);
        assertThat(edited.soldQuantity()).isEqualTo(2);
    }

    @Test
    void shouldHideLotOfAnotherOrganizer() {
        UUID owner = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID other = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = lotService.createDraft(owner, newEvent(owner), lotRequest("Lote 1", 5000, 100)).id();

        assertThatThrownBy(() -> lotService.update(other, lotId, lotRequest("Lote 1", 5000, 100)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("not found");
    }

    @Test
    void shouldRejectEditOfClosedLot() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = lotService.createDraft(organizerId, newEvent(organizerId),
                lotRequest("Lote 1", 5000, 100)).id();
        publishLot(lotId);
        jdbc.update("update lot set status = 'CLOSED' where id = ?", lotId);

        assertThatThrownBy(() -> lotService.update(organizerId, lotId, lotRequest("Lote 1", 5000, 200)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cannot be edited");
    }

    @Test
    void shouldPublishLotWithImmediateStart() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = draftLotInEventStartingIn(organizerId, 60);

        LotResponse lot = lotService.publish(organizerId, lotId,
                new PublishLotRequest(null, Instant.now().plus(30, ChronoUnit.DAYS)));

        assertThat(lot.status()).isEqualTo(LotStatus.PUBLISHED);
        assertThat(lot.salesStartAt()).isNotNull();
        assertThat(lot.salesEndAt()).isNotNull();
    }

    @Test
    void shouldPublishLotWithScheduledStart() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = draftLotInEventStartingIn(organizerId, 60);
        Instant start = Instant.now().plus(10, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS);

        LotResponse lot = lotService.publish(organizerId, lotId,
                new PublishLotRequest(start, Instant.now().plus(30, ChronoUnit.DAYS)));

        assertThat(lot.salesStartAt()).isEqualTo(start);
    }

    @Test
    void shouldRejectSalesEndAfterEventStart() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = draftLotInEventStartingIn(organizerId, 10);

        assertThatThrownBy(() -> lotService.publish(organizerId, lotId,
                new PublishLotRequest(null, Instant.now().plus(20, ChronoUnit.DAYS))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("event start");
    }

    @Test
    void shouldRejectStartInThePastAndEndNotAfterStart() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = draftLotInEventStartingIn(organizerId, 60);

        assertThatThrownBy(() -> lotService.publish(organizerId, lotId,
                new PublishLotRequest(Instant.now().minus(1, ChronoUnit.DAYS),
                        Instant.now().plus(30, ChronoUnit.DAYS))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("past");

        Instant start = Instant.now().plus(10, ChronoUnit.DAYS);
        assertThatThrownBy(() -> lotService.publish(organizerId, lotId, new PublishLotRequest(start, start)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("after the start");
    }

    @Test
    void shouldRejectPublishingTwice() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = draftLotInEventStartingIn(organizerId, 60);
        PublishLotRequest period = new PublishLotRequest(null, Instant.now().plus(30, ChronoUnit.DAYS));
        lotService.publish(organizerId, lotId, period);

        assertThatThrownBy(() -> lotService.publish(organizerId, lotId, period))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("draft");
    }

    @Test
    void shouldRejectPublishFromAnOrganizerThatIsNotApproved() {
        UUID organizerId = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = draftLotInEventStartingIn(organizerId, 60);
        jdbc.update("""
            update organizer_profile set status = 'PENDING', decided_by = null, decided_at = null
            where account_id = ?""", organizerId);

        assertThatThrownBy(() -> lotService.publish(organizerId, lotId,
                new PublishLotRequest(null, Instant.now().plus(30, ChronoUnit.DAYS))))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void shouldHideLotOfAnotherOrganizerOnPublish() {
        UUID owner = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID other = CatalogTestData.newApprovedOrganizer(jdbc);
        UUID lotId = draftLotInEventStartingIn(owner, 60);

        assertThatThrownBy(() -> lotService.publish(other, lotId,
                new PublishLotRequest(null, Instant.now().plus(30, ChronoUnit.DAYS))))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("not found");
    }
}
