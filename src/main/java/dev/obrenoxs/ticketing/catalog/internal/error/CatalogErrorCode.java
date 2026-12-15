package dev.obrenoxs.ticketing.catalog.internal.error;

import dev.obrenoxs.ticketing.platform.api.error.ErrorCode;

public enum CatalogErrorCode implements ErrorCode {
    STATE_NOT_FOUND(404),
    CATEGORY_NOT_FOUND(422),
    CITY_NOT_FOUND(422);

    private final int status;

    CatalogErrorCode(int status) {
        this.status = status;
    }

    @Override
    public int status() {
        return status;
    }
}
