package dev.obrenoxs.ticketing.platform.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlatformTablesMigrationIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    private UUID newAccount() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO account (id, email, name, password_hash, role, status,
                                     cpf_encrypted, cpf_key_version, cpf_hmac)
                VALUES (?, ?, 'Test', 'hash', 'BUYER', 'ACTIVE',
                        decode(md5(?), 'hex'), 1, decode(md5(?), 'hex'))
                """, id, id + "@example.com", id.toString(), id.toString());
        return id;
    }

    private int insertKeyOnConflictDoNothing(UUID accountId, UUID key) {
        return jdbc.update("""
                INSERT INTO idempotency_key (account_id, key, operation, request_hash, status)
                VALUES (?, ?, 'RESERVE', decode(md5('body'), 'hex'), 'IN_PROGRESS')
                ON CONFLICT DO NOTHING
                """, accountId, key);
    }

    private void insertKey(UUID accountId, String status, Integer responseStatus) {
        jdbc.update("""
                INSERT INTO idempotency_key (account_id, key, operation, request_hash, status, response_status)
                VALUES (?, ?, 'RESERVE', decode(md5('body'), 'hex'), ?, ?)
                """, accountId, UUID.randomUUID(), status, responseStatus);
    }

    private int insertTask(String type, String dedupKey, String status) {
        return jdbc.update("""
                INSERT INTO outbox_task (id, type, reference_id, dedup_key, status)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT DO NOTHING
                """, UUID.randomUUID(), type, UUID.randomUUID(), dedupKey, status);
    }

    @Test
    void shouldLetOnlyTheFirstInsertOfAKeyWin() {
        UUID account = newAccount();
        UUID key = UUID.randomUUID();

        assertThat(insertKeyOnConflictDoNothing(account, key)).isEqualTo(1);
        assertThat(insertKeyOnConflictDoNothing(account, key)).isZero();
    }

    @Test
    void shouldScopeKeysPerAccount() {
        UUID key = UUID.randomUUID();

        assertThat(insertKeyOnConflictDoNothing(newAccount(), key)).isEqualTo(1);
        assertThat(insertKeyOnConflictDoNothing(newAccount(), key)).isEqualTo(1);
    }

    @Test
    void shouldRejectAnUnknownIdempotencyStatus() {
        UUID account = newAccount();

        assertThatThrownBy(() -> insertKey(account, "WHATEVER", null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRequireTheResponseStatusWhenCompleted() {
        UUID account = newAccount();

        assertThatThrownBy(() -> insertKey(account, "COMPLETED", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        insertKey(account, "COMPLETED", 201); // com o status HTTP, passa
    }

    @Test
    void shouldNeverDuplicateAnOutboxTask() {
        String dedup = "ISSUE_INVOICE:" + UUID.randomUUID();

        assertThat(insertTask("ISSUE_INVOICE", dedup, "PENDING")).isEqualTo(1);
        assertThat(insertTask("ISSUE_INVOICE", dedup, "PENDING")).isZero();
    }

    @Test
    void shouldRejectUnknownOutboxTypeAndStatus() {
        assertThatThrownBy(() -> insertTask("MAKE_COFFEE", "k:" + UUID.randomUUID(), "PENDING"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertTask("ISSUE_INVOICE", "k:" + UUID.randomUUID(), "STUCK"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
