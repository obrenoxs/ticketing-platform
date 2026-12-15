package dev.obrenoxs.ticketing.catalog.internal.dto;

import dev.obrenoxs.ticketing.catalog.internal.domain.Event;
import dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus;

import java.time.Instant;
import java.util.UUID;

public record EventResponse(UUID id, String name, String description, String imageKey,
                            short categoryId, int cityId, String venueName, String venueAddress,
                            Instant startsAt, EventStatus status) {

    public static EventResponse from(Event event) {
        return new EventResponse(event.getId(), event.getName(), event.getDescription(),
                event.getImageKey(), event.getCategoryId(), event.getCityId(), event.getVenueName(),
                event.getVenueAddress(), event.getStartsAt(), event.getStatus());
    }
}
