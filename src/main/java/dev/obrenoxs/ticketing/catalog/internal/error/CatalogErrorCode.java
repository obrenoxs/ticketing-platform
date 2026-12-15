package dev.obrenoxs.ticketing.catalog.internal.error;

import dev.obrenoxs.ticketing.platform.api.error.ErrorCode;

public enum CatalogErrorCode implements ErrorCode {
    STATE_NOT_FOUND(404),
    CATEGORY_NOT_FOUND(422),
    CITY_NOT_FOUND(422),
    EVENT_NOT_FOUND(404),
    EVENT_NOT_EDITABLE(409),
    EVENT_LOCKED_AFTER_SALE(409),
    EVENT_DATE_CONFLICTS_WITH_LOTS(409),
    EVENT_CHANGED_CONCURRENTLY(409),
    LOT_NOT_FOUND(404),
    LOT_NOT_EDITABLE(409),
    LOT_LOCKED_AFTER_PUBLISH(409),
    LOT_QUANTITY_CANNOT_DECREASE(409),
    LOT_CHANGED_CONCURRENTLY(409),
    LOT_NOT_IN_DRAFT(409),
    LOT_PERIOD_INVALID(422),
    EVENT_NOT_IN_DRAFT(409),
    EVENT_DATE_IN_THE_PAST(422),
    EVENT_WITHOUT_LOTS(409);

    private final int status;

    CatalogErrorCode(int status) {
        this.status = status;
    }

    @Override
    public int status() {
        return status;
    }
}
