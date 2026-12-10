package dev.obrenoxs.ticketing.catalog.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CatalogTablesMigrationIntegrationTest extends AbstractIntegrationTest {

    private static final String FUTURE_START = "now() + interval '1 day'";
    private static final String FUTURE_END = "now() + interval '2 days'";

    @Autowired JdbcTemplate jdbc;

    private UUID organizer;
    private UUID event;

    @BeforeEach
    void setUp() {
        jdbc.update("INSERT INTO state (id, abbreviation, name) VALUES (99, 'ZZ', 'Test State') ON CONFLICT DO NOTHING");
        jdbc.update("INSERT INTO city (id, state_id, name, normalized_name) "
                + "VALUES (9999999, 99, 'Test City', 'test city') ON CONFLICT DO NOTHING");
        jdbc.update("INSERT INTO category (id, name, slug) "
                + "VALUES (30000, 'Test Category', 'test-category') ON CONFLICT DO NOTHING");
        organizer = newOrganizer();
        event = insertEvent(organizer, "DRAFT");
    }

    private UUID newOrganizer() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO account (id, email, name, password_hash, role, status,
                                     cpf_encrypted, cpf_key_version, cpf_hmac)
                VALUES (?, ?, 'Test', 'hash', 'ORGANIZER', 'ACTIVE',
                        decode(md5(?), 'hex'), 1, decode(md5(?), 'hex'))
                """, id, id + "@example.com", id.toString(), id.toString());
        jdbc.update("INSERT INTO organizer_profile (account_id, public_name, status) VALUES (?, 'Test Org', 'PENDING')", id);
        return id;
    }

    private UUID insertEvent(UUID organizerId, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO event (id, organizer_id, name, normalized_name, category_id, city_id,
                                   venue_name, venue_address, starts_at, status)
                VALUES (?, ?, 'Show', 'show', 30000, 9999999, 'Arena', 'Rua A, 1',
                        now() + interval '30 days', ?)
                """, id, organizerId, status);
        return id;
    }

    private void insertLot(UUID eventId, String status, int price, int total,
                           int reserved, int sold, String start, String end) {
        jdbc.update("INSERT INTO lot (id, event_id, name, price_cents, total_quantity, reserved_quantity, "
                        + "sold_quantity, sales_start_at, sales_end_at, status) "
                        + "VALUES (?, ?, 'Lote 1', ?, ?, ?, ?, " + start + ", " + end + ", ?)",
                UUID.randomUUID(), eventId, price, total, reserved, sold, status);
    }

    private void insertValidLot(String status) {
        insertLot(event, status, 5000, 100, 0, 0, FUTURE_START, FUTURE_END);
    }

    @Test
    void shouldStoreAnEventAndAnEmptyLotWithDefaults() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO lot (id, event_id, name, price_cents, total_quantity, status)
                VALUES (?, ?, 'Lote 1', 5000, 100, 'DRAFT')
                """, id, event);

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT reserved_quantity, sold_quantity, version FROM lot WHERE id = ?", id);

        assertThat(row).containsEntry("reserved_quantity", 0)
                .containsEntry("sold_quantity", 0)
                .containsEntry("version", 0);
    }

    @Test
    void shouldRejectAnInvalidEventStatus() {
        assertThatThrownBy(() -> insertEvent(organizer, "ARCHIVED"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectAnEventWithAnUnknownCity() {
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO event (id, organizer_id, name, normalized_name, category_id, city_id,
                                   venue_name, venue_address, starts_at, status)
                VALUES (?, ?, 'Show', 'show', 30000, 1, 'Arena', 'Rua A, 1', now(), 'DRAFT')
                """, UUID.randomUUID(), organizer))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectDuplicateReferenceData() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO state (id, abbreviation, name) VALUES (98, 'ZZ', 'Other')"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO category (id, name, slug) VALUES (30001, 'Test Category', 'other-slug')"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO category (id, name, slug) VALUES (30002, 'Other Name', 'test-category')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectACityOfAnUnknownState() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO city (id, state_id, name, normalized_name) VALUES (9999998, 97, 'X', 'x')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectALotOfAnUnknownEvent() {
        assertThatThrownBy(() -> insertLot(UUID.randomUUID(), "DRAFT", 5000, 100, 0, 0, "NULL", "NULL"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldAcceptAPublishedLotWithAPeriod() {
        insertValidLot("PUBLISHED");
    }

    @Test
    void shouldRejectAnInvalidLotStatus() {
        assertThatThrownBy(() -> insertValidLot("OPEN"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectANonPositivePrice() {
        assertThatThrownBy(() -> insertLot(event, "DRAFT", 0, 100, 0, 0, "NULL", "NULL"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectANonPositiveTotalQuantity() {
        assertThatThrownBy(() -> insertLot(event, "DRAFT", 5000, 0, 0, 0, "NULL", "NULL"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectNegativeReservedOrSoldQuantities() {
        assertThatThrownBy(() -> insertLot(event, "DRAFT", 5000, 100, -1, 0, "NULL", "NULL"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertLot(event, "DRAFT", 5000, 100, 0, -1, "NULL", "NULL"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectMoreReservedAndSoldThanTheTotal() {
        assertThatThrownBy(() -> insertLot(event, "DRAFT", 5000, 100, 60, 41, "NULL", "NULL"))
                .isInstanceOf(DataIntegrityViolationException.class);
        insertLot(event, "DRAFT", 5000, 100, 60, 40, "NULL", "NULL");
    }

    @Test
    void shouldRejectAPeriodWhereTheStartIsNotBeforeTheEnd() {
        assertThatThrownBy(() -> insertLot(event, "PUBLISHED", 5000, 100, 0, 0, FUTURE_END, FUTURE_START))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertLot(event, "PUBLISHED", 5000, 100, 0, 0, FUTURE_START, FUTURE_START))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRequireAPeriodUnlessTheLotIsADraft() {
        insertLot(event, "DRAFT", 5000, 100, 0, 0, "NULL", "NULL");

        assertThatThrownBy(() -> insertLot(event, "PUBLISHED", 5000, 100, 0, 0, "NULL", "NULL"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertLot(event, "PUBLISHED", 5000, 100, 0, 0, FUTURE_START, "NULL"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}