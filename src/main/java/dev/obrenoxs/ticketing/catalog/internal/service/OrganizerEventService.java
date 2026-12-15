package dev.obrenoxs.ticketing.catalog.internal.service;

import dev.obrenoxs.ticketing.catalog.internal.domain.Event;
import dev.obrenoxs.ticketing.catalog.internal.dto.CreateEventRequest;
import dev.obrenoxs.ticketing.catalog.internal.dto.EventResponse;
import dev.obrenoxs.ticketing.catalog.internal.error.CatalogErrorCode;
import dev.obrenoxs.ticketing.catalog.internal.repository.EventRepository;
import dev.obrenoxs.ticketing.platform.api.error.BusinessException;
import dev.obrenoxs.ticketing.platform.api.id.IdGenerator;
import dev.obrenoxs.ticketing.platform.api.time.DatabaseClock;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class OrganizerEventService {

    private final EventRepository events;
    private final ReferenceDataService reference;
    private final IdGenerator ids;
    private final DatabaseClock clock;

    public OrganizerEventService(EventRepository events, ReferenceDataService reference,
                                 IdGenerator ids, DatabaseClock clock) {
        this.events = events;
        this.reference = reference;
        this.ids = ids;
        this.clock = clock;
    }

    public EventResponse createDraft(UUID organizerId, CreateEventRequest request) {
        if (!reference.categoryExists(request.categoryId())) {
            throw new BusinessException(CatalogErrorCode.CATEGORY_NOT_FOUND,
                    "Category not found: " + request.categoryId());
        }
        if (!reference.cityExists(request.cityId())) {
            throw new BusinessException(CatalogErrorCode.CITY_NOT_FOUND,
                    "City not found: " + request.cityId());
        }
        Event event = Event.createDraft(ids.next(), organizerId, request.name(), request.description(),
                request.imageKey(), request.categoryId(), request.cityId(), request.venueName(),
                request.venueAddress(), request.startsAt(), clock.now());
        return EventResponse.from(events.save(event));
    }
}
