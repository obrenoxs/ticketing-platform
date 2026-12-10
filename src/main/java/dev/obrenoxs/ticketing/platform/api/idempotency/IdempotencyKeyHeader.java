package dev.obrenoxs.ticketing.platform.api.idempotency;

import dev.obrenoxs.ticketing.platform.api.error.BusinessException;

import java.util.UUID;

public final class IdempotencyKeyHeader {

    public static final String NAME = "Idempotency-Key";

    private IdempotencyKeyHeader() {
    }

    public static UUID parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(IdempotencyErrorCode.IDEMPOTENCY_KEY_REQUIRED,
                    "Header " + NAME + " is required.");
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(IdempotencyErrorCode.IDEMPOTENCY_KEY_INVALID,
                    "Header " + NAME + " must be a valid UUID.");
        }
    }
}