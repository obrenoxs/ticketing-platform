package dev.obrenoxs.ticketing.catalog.internal.dto;

import dev.obrenoxs.ticketing.catalog.internal.domain.Lot;
import dev.obrenoxs.ticketing.catalog.internal.domain.LotStatus;

import java.time.Instant;
import java.util.UUID;

public record LotResponse(UUID id, UUID eventId, String name, int priceCents, int totalQuantity,
                          int reservedQuantity, int soldQuantity,
                          Instant salesStartAt, Instant salesEndAt, LotStatus status) {

    public static LotResponse from(Lot lot) {
        return new LotResponse(lot.getId(), lot.getEventId(), lot.getName(), lot.getPriceCents(),
                lot.getTotalQuantity(), lot.getReservedQuantity(), lot.getSoldQuantity(),
                lot.getSalesStartAt(), lot.getSalesEndAt(), lot.getStatus());
    }
}
