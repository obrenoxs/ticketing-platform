package dev.obrenoxs.ticketing.catalog.internal.error;

import dev.obrenoxs.ticketing.platform.api.error.ErrorCode;

public enum CatalogErrorCode implements ErrorCode {
    STATE_NOT_FOUND(404);

    private final int status;

    CatalogErrorCode(int status) {
        this.status = status;
    }

    @Override
    public int status() {
        return status;
    }
}
