package dev.obrenoxs.ticketing.platform.api.idempotency;

import org.springframework.http.ResponseEntity;

public record IdempotentResponse<T>(int status, T body, boolean replayed) {

    public ResponseEntity<T> toResponseEntity() {
        return ResponseEntity.status(status)
                .header("Idempotent-Replayed", String.valueOf(replayed))
                .body(body);
    }
}