package dev.obrenoxs.ticketing.platform.api;

public class IdempotencyKeyInUseException extends BusinessException {

    public IdempotencyKeyInUseException(String message) {
        super(IdempotencyErrorCode.IDEMPOTENCY_REQUEST_IN_PROGRESS, message);
    }
}