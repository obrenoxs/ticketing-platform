package dev.obrenoxs.ticketing.platform.internal;

import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

public final class PlatformTestData {

    private PlatformTestData() {
    }

    public static UUID newAccount(JdbcTemplate jdbc) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO account (id, email, name, password_hash, role, status,
                                     cpf_encrypted, cpf_key_version, cpf_hmac)
                VALUES (?, ?, 'Test', 'hash', 'BUYER', 'ACTIVE',
                        decode(md5(?), 'hex'), 1, decode(md5(?), 'hex'))
                """, id, id + "@example.com", id.toString(), id.toString());
        return id;
    }
}