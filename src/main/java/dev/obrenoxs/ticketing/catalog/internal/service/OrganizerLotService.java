package dev.obrenoxs.ticketing.catalog.internal.service;

import dev.obrenoxs.ticketing.catalog.internal.domain.Event;
import dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus;
import dev.obrenoxs.ticketing.catalog.internal.domain.Lot;
import dev.obrenoxs.ticketing.catalog.internal.dto.LotRequest;
import dev.obrenoxs.ticketing.catalog.internal.dto.LotResponse;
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
public class OrganizerLotService {

    private final EventRepository events;
    private final LotRepository lots;
    private final IdGenerator ids;
    private final DatabaseClock clock;

    public OrganizerLotService(EventRepository events, LotRepository lots,
                               IdGenerator ids, DatabaseClock clock) {
        this.events = events;
        this.lots = lots;
        this.ids = ids;
        this.clock = clock;
    }

    public LotResponse createDraft(UUID organizerId, UUID eventId, LotRequest request) {
        Event event = events.findByIdAndOrganizerId(eventId, organizerId)
                .orElseThrow(() -> new BusinessException(CatalogErrorCode.EVENT_NOT_FOUND,
                        "Event not found: " + eventId));
        if (event.getStatus() == EventStatus.CANCELED) {
            throw new BusinessException(CatalogErrorCode.EVENT_NOT_EDITABLE,
                    "Cannot add lots to a canceled event");
        }
        Lot lot = Lot.createDraft(ids.next(), eventId, request.name(), request.priceCents(),
                request.totalQuantity(), clock.now());
        return LotResponse.from(lots.save(lot));
    }

    @Transactional
    public LotResponse update(UUID organizerId, UUID lotId, LotRequest request) {
        Lot lot = lots.findById(lotId)
                .filter(l -> events.findByIdAndOrganizerId(l.getEventId(), organizerId).isPresent())
                .orElseThrow(() -> new BusinessException(CatalogErrorCode.LOT_NOT_FOUND,
                        "Lot not found: " + lotId));
        Instant now = clock.now();
        int updated = switch (lot.getStatus()) {
            case DRAFT -> lots.updateDraft(lotId, request.name(), request.priceCents(),
                    request.totalQuantity(), now);
            case PUBLISHED -> updatePublished(lot, request, now);
            case CLOSED, CANCELED -> throw new BusinessException(CatalogErrorCode.LOT_NOT_EDITABLE,
                    "Lot cannot be edited in status " + lot.getStatus());
        };
        if (updated == 0) {
            throw new BusinessException(CatalogErrorCode.LOT_CHANGED_CONCURRENTLY,
                    "Lot changed during the update, try again");
        }
        return LotResponse.from(lots.findById(lotId).orElseThrow());
    }

    private int updatePublished(Lot lot, LotRequest request, Instant now) {
        if (!lot.getName().equals(request.name()) || lot.getPriceCents() != request.priceCents()) {
            throw new BusinessException(CatalogErrorCode.LOT_LOCKED_AFTER_PUBLISH,
                    "Name and price are locked after the lot is published");
        }
        if (request.totalQuantity() < lot.getTotalQuantity()) {
            throw new BusinessException(CatalogErrorCode.LOT_QUANTITY_CANNOT_DECREASE,
                    "Quantity cannot decrease after the lot is published");
        }
        return lots.increaseQuantityIfPublished(lot.getId(), request.totalQuantity(), now);
    }
}
