package dev.obrenoxs.ticketing.catalog.internal.repository;

import dev.obrenoxs.ticketing.platform.internal.PlatformTestData;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

public final class CatalogTestData {

    private CatalogTestData() {
    }

    public static UUID newApprovedOrganizer(JdbcTemplate jdbc) {
        UUID organizerId = PlatformTestData.newAccount(jdbc);
        UUID adminId = PlatformTestData.newAccount(jdbc);
        jdbc.update("""
                INSERT INTO organizer_profile (account_id, public_name, status, decided_by, decided_at, created_at)
                VALUES (?, 'Organizer', 'APPROVED', ?, now(), now())
                """, organizerId, adminId);
        return organizerId;
    }
}
