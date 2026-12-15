package dev.obrenoxs.ticketing.catalog.internal.service;

import dev.obrenoxs.ticketing.auth.api.OrganizerApprovals;
import dev.obrenoxs.ticketing.catalog.internal.domain.Event;
import dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus;
import dev.obrenoxs.ticketing.catalog.internal.domain.LotStatus;
import dev.obrenoxs.ticketing.catalog.internal.domain.TextNormalizer;
import dev.obrenoxs.ticketing.catalog.internal.dto.EventRequest;
import dev.obrenoxs.ticketing.catalog.internal.dto.EventResponse;
import dev.obrenoxs.ticketing.catalog.internal.error.CatalogErrorCode;
import dev.obrenoxs.ticketing.catalog.internal.repository.EventRepository;
import dev.obrenoxs.ticketing.catalog.internal.repository.LotRepository;
import dev.obrenoxs.ticketing.platform.api.error.BusinessException;
import dev.obrenoxs.ticketing.platform.api.id.IdGenerator;
import dev.obrenoxs.ticketing.platform.api.time.DatabaseClock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class OrganizerEventService {

    private final EventRepository events;
    private final ReferenceDataService reference;
    private final IdGenerator ids;
    private final DatabaseClock clock;
    private final LotRepository lots;
    OrganizerApprovals approvals;

    public OrganizerEventService(EventRepository events, ReferenceDataService reference,
                                 IdGenerator ids, DatabaseClock clock, LotRepository lots, OrganizerApprovals approvals) {
        this.events = events;
        this.reference = reference;
        this.ids = ids;
        this.clock = clock;
        this.lots = lots;
        this.approvals = approvals;
    }

    public EventResponse createDraft(UUID organizerId, EventRequest request) {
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

    private void requireReferences(short categoryId, int cityId) {
        if (!reference.categoryExists(categoryId)) {
            throw new BusinessException(CatalogErrorCode.CATEGORY_NOT_FOUND,
                    "Category not found: " + categoryId);
        }
        if (!reference.cityExists(cityId)) {
            throw new BusinessException(CatalogErrorCode.CITY_NOT_FOUND, "City not found: " + cityId);
        }
    }

    @Transactional
    public EventResponse update(UUID organizerId, UUID eventId, EventRequest request) {
        requireReferences(request.categoryId(), request.cityId());
        Event event = events.findForUpdateByIdAndOrganizerId(eventId, organizerId)
                .orElseThrow(() -> new BusinessException(CatalogErrorCode.EVENT_NOT_FOUND,
                        "Event not found: " + eventId));
        if (event.getStatus() == EventStatus.CANCELED) {
            throw new BusinessException(CatalogErrorCode.EVENT_NOT_EDITABLE, "Canceled event cannot be edited");
        }
        Instant now = clock.now();
        int updated;
        if (changesLockableFields(event, request)) {
            if (event.getFirstSaleAt() != null) {
                throw new BusinessException(CatalogErrorCode.EVENT_LOCKED_AFTER_SALE,
                        "Event fields are locked after the first sale");
            }
            if (!event.getStartsAt().equals(request.startsAt())
                    && lots.existsByEventIdAndStatusNotAndSalesEndAtAfter(
                    eventId, LotStatus.CANCELED, request.startsAt())) {
                throw new BusinessException(CatalogErrorCode.EVENT_DATE_CONFLICTS_WITH_LOTS,
                        "A lot sells beyond the new event date");
            }
            updated = events.updateAllIfNoSale(eventId, organizerId, request.name(),
                    TextNormalizer.normalize(request.name()), request.description(), request.imageKey(),
                    request.categoryId(), request.cityId(), request.venueName(), request.venueAddress(),
                    request.startsAt(), now);
        } else {
            updated = events.updateTextIfNotCanceled(eventId, organizerId, request.description(),
                    request.imageKey(), now);
        }
        if (updated == 0) {
            throw new BusinessException(CatalogErrorCode.EVENT_CHANGED_CONCURRENTLY,
                    "Event changed during the update, try again");
        }
        return EventResponse.from(events.findById(eventId).orElseThrow());
    }

    @Transactional
    public EventResponse publish(UUID organizerId, UUID eventId) {
        approvals.requireApproved(organizerId);
        Event event = events.findForUpdateByIdAndOrganizerId(eventId, organizerId)
                .orElseThrow(() -> new BusinessException(CatalogErrorCode.EVENT_NOT_FOUND,
                        "Event not found: " + eventId));
        if (event.getStatus() != EventStatus.DRAFT) {
            throw new BusinessException(CatalogErrorCode.EVENT_NOT_IN_DRAFT, "Event is not in draft");
        }
        Instant now = clock.now();
        if (!event.getStartsAt().isAfter(now)) {
            throw new BusinessException(CatalogErrorCode.EVENT_DATE_IN_THE_PAST,
                    "Event start must be in the future");
        }
        if (!lots.existsByEventIdAndStatusNot(eventId, LotStatus.CANCELED)) {
            throw new BusinessException(CatalogErrorCode.EVENT_WITHOUT_LOTS,
                    "Event needs at least one lot");
        }
        if (events.publishIfDraft(eventId, organizerId, now) == 0) {
            throw new BusinessException(CatalogErrorCode.EVENT_CHANGED_CONCURRENTLY,
                    "Event changed during the update, try again");
        }
        return EventResponse.from(events.findById(eventId).orElseThrow());
    }

    private boolean changesLockableFields(Event e, EventRequest r) {
        return !e.getName().equals(r.name())
                || e.getCategoryId() != r.categoryId()
                || e.getCityId() != r.cityId()
                || !e.getVenueName().equals(r.venueName())
                || !e.getVenueAddress().equals(r.venueAddress())
                || !e.getStartsAt().equals(r.startsAt());
    }
}
