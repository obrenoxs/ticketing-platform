package dev.obrenoxs.ticketing.platform.api.idempotency;

import dev.obrenoxs.ticketing.platform.api.error.BusinessException;

public class IdempotencyKeyInUseException extends BusinessException {

    public IdempotencyKeyInUseException(String message) {
        super(IdempotencyErrorCode.IDEMPOTENCY_REQUEST_IN_PROGRESS, message);
    }
}