package dev.obrenoxs.ticketing.platform.api.idempotency;

import dev.obrenoxs.ticketing.platform.api.error.BusinessException;

public class IdempotencyKeyReuseException extends BusinessException {

    public IdempotencyKeyReuseException() {
        super(IdempotencyErrorCode.IDEMPOTENCY_KEY_REUSED,
                "Idempotency key already used with a different request.");
    }
}