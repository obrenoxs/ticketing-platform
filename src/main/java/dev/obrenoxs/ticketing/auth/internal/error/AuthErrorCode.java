package dev.obrenoxs.ticketing.auth.internal.error;

import dev.obrenoxs.ticketing.platform.api.error.ErrorCode;

public enum AuthErrorCode implements ErrorCode {

    INVALID_VERIFICATION_TOKEN(400),
    INVALID_CREDENTIALS(401),
    INVALID_REFRESH_TOKEN(401),
    ORGANIZER_NOT_FOUND(404),
    ORGANIZER_ALREADY_DECIDED(409),
    ORGANIZER_NOT_APPROVED(403);

    private final int status;

    AuthErrorCode(int status) {
        this.status = status;
    }

    @Override
    public int status() {
        return status;
    }
}
