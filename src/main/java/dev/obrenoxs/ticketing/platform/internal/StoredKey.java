package dev.obrenoxs.ticketing.platform.internal;

record StoredKey(String operation, byte[] requestHash, IdempotencyStatus status,
                 Integer responseStatus, String responseBody, boolean abandoned) {
}
