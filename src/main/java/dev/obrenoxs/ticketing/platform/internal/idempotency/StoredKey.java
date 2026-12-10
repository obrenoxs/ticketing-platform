package dev.obrenoxs.ticketing.platform.internal.idempotency;

public record StoredKey(String operation, byte[] requestHash, IdempotencyStatus status,
                        Integer responseStatus, String responseBody, boolean abandoned) {
}
