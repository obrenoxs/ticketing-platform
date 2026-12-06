package dev.obrenoxs.ticketing.platform.api;

public enum IdempotencyErrorCode implements ErrorCode {

    IDEMPOTENCY_KEY_REQUIRED(400),
    IDEMPOTENCY_KEY_INVALID(400),
    IDEMPOTENCY_REQUEST_IN_PROGRESS(409),
    IDEMPOTENCY_KEY_REUSED(422);

    private final int status;

    IdempotencyErrorCode(int status) {
        this.status = status;
    }

    @Override
    public int status() {
        return status;
    }
}