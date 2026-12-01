package dev.obrenoxs.ticketing.auth.internal;

import dev.obrenoxs.ticketing.auth.internal.domain.Account;
import dev.obrenoxs.ticketing.auth.internal.domain.OrganizerProfile;
import dev.obrenoxs.ticketing.auth.internal.domain.Role;
import dev.obrenoxs.ticketing.auth.internal.repository.AccountRepository;
import dev.obrenoxs.ticketing.auth.internal.repository.OrganizerProfileRepository;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

public class AuthTestData {

    private static final Instant NOW = Instant.parse("2026-11-20T12:00:00Z");

    private final AccountRepository accounts;
    private final OrganizerProfileRepository profiles;

    public AuthTestData(AccountRepository accounts, OrganizerProfileRepository profiles) {
        this.accounts = accounts;
        this.profiles = profiles;
    }

    public UUID account(Role role) {
        UUID id = UUID.randomUUID();
        accounts.saveAndFlush(Account.register(id, id + "@example.com", "Test", "hash",
                random(40), 1, random(32), NOW, role));
        return id;
    }

    public UUID pendingOrganizer() {
        UUID id = account(Role.ORGANIZER);
        profiles.saveAndFlush(OrganizerProfile.request(id, "Rock Producoes", NOW));
        return id;
    }

    private static byte[] random(int size) {
        byte[] bytes = new byte[size];
        new SecureRandom().nextBytes(bytes);
        return bytes;
    }
}