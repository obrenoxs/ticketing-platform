package dev.obrenoxs.ticketing.platform.api;

public class IdempotencyKeyReuseException extends BusinessException {

    public IdempotencyKeyReuseException() {
        super(IdempotencyErrorCode.IDEMPOTENCY_KEY_REUSED,
                "Idempotency key already used with a different request.");
    }
}