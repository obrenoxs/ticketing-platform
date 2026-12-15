package dev.obrenoxs.ticketing.catalog.internal.domain;

import dev.obrenoxs.ticketing.platform.api.persistence.AssignedIdEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lot")
public class Lot extends AssignedIdEntity {

    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "price_cents", nullable = false)
    private int priceCents;

    @Column(name = "total_quantity", nullable = false)
    private int totalQuantity;

    @Column(name = "reserved_quantity", insertable = false, updatable = false)
    private int reservedQuantity;

    @Column(name = "sold_quantity", insertable = false, updatable = false)
    private int soldQuantity;

    @Column(name = "sales_start_at")
    private Instant salesStartAt;

    @Column(name = "sales_end_at")
    private Instant salesEndAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LotStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Lot() {
    }

    private Lot(UUID id) {
        super(id);
    }

    public static Lot createDraft(UUID id, UUID eventId, String name, int priceCents,
                                  int totalQuantity, Instant now) {
        Lot lot = new Lot(id);
        lot.eventId = eventId;
        lot.name = name.trim();
        lot.priceCents = priceCents;
        lot.totalQuantity = totalQuantity;
        lot.status = LotStatus.DRAFT;
        lot.createdAt = now;
        lot.updatedAt = now;
        return lot;
    }

    public UUID getEventId() { return eventId; }
    public String getName() { return name; }
    public int getPriceCents() { return priceCents; }
    public int getTotalQuantity() { return totalQuantity; }
    public int getReservedQuantity() { return reservedQuantity; }
    public int getSoldQuantity() { return soldQuantity; }
    public Instant getSalesStartAt() { return salesStartAt; }
    public Instant getSalesEndAt() { return salesEndAt; }
    public LotStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
