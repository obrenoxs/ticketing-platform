package dev.obrenoxs.ticketing.auth.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.auth.internal.job.ExpiredTokensCleanupJob;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ExpiredTokensCleanupJobIntegrationTest extends AbstractIntegrationTest {

    private static final int TEN_DAYS_AGO = -10 * 24 * 3600;
    private static final int ONE_DAY_AGO = -24 * 3600;
    private static final int IN_ONE_DAY = 24 * 3600;

    @Autowired
    ExpiredTokensCleanupJob job;
    @Autowired JdbcTemplate jdbc;

    private UUID account;

    @BeforeEach
    void setUp() {
        account = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO account (id, email, name, password_hash, role, status,
                                     cpf_encrypted, cpf_key_version, cpf_hmac)
                VALUES (?, ?, 'Test', 'hash', 'BUYER', 'ACTIVE',
                        decode(md5(?), 'hex'), 1, decode(md5(?), 'hex'))
                """, account, account + "@example.com", account.toString(), account.toString());
    }

    private UUID insertRefreshToken(int expiresInSeconds) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO refresh_token (id, account_id, family_id, token_hash, expires_at)
                VALUES (?, ?, ?, decode(md5(?), 'hex'), now() + make_interval(secs => ?))
                """, id, account, UUID.randomUUID(), id.toString(), expiresInSeconds);
        return id;
    }

    private UUID insertVerificationToken(int expiresInSeconds) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO email_verification_token (id, account_id, token_hash, expires_at)
                VALUES (?, ?, decode(md5(?), 'hex'), now() + make_interval(secs => ?))
                """, id, account, id.toString(), expiresInSeconds);
        return id;
    }

    private boolean exists(String table, UUID id) {
        Integer count = jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE id = ?",
                Integer.class, id);
        return count != null && count == 1;
    }

    @Test
    void shouldDeleteOnlyRefreshTokensExpiredLongAgo() {
        UUID old = insertRefreshToken(TEN_DAYS_AGO);
        UUID recentlyExpired = insertRefreshToken(ONE_DAY_AGO);
        UUID valid = insertRefreshToken(IN_ONE_DAY);

        job.run();

        assertThat(exists("refresh_token", old)).isFalse();
        assertThat(exists("refresh_token", recentlyExpired)).isTrue();
        assertThat(exists("refresh_token", valid)).isTrue();
    }

    @Test
    void shouldDeleteOnlyVerificationTokensExpiredLongAgo() {
        UUID old = insertVerificationToken(TEN_DAYS_AGO);
        UUID recentlyExpired = insertVerificationToken(ONE_DAY_AGO);
        UUID valid = insertVerificationToken(IN_ONE_DAY);

        job.run();

        assertThat(exists("email_verification_token", old)).isFalse();
        assertThat(exists("email_verification_token", recentlyExpired)).isTrue();
        assertThat(exists("email_verification_token", valid)).isTrue();
    }

    @Test
    void shouldRunHourlyUnderTheExpectedName() {
        assertThat(job.name()).isEqualTo("auth-expired-tokens-cleanup");
        assertThat(job.interval()).isEqualTo(Duration.ofHours(1));
    }
}