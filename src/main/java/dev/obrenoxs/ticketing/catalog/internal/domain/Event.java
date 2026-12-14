package dev.obrenoxs.ticketing.catalog.internal.domain;

import dev.obrenoxs.ticketing.platform.api.persistence.AssignedIdEntity;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "event")
public class Event extends AssignedIdEntity {

    @Column(name = "organizer_id", nullable = false, updatable = false)
    private UUID organizerId;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "normalized_name", nullable = false, length = 150)
    private String normalizedName;

    private String description;

    @Column(name = "image_key")
    private String imageKey;

    @Column(name = "category_id", nullable = false)
    private short categoryId;

    @Column(name = "city_id", nullable = false)
    private int cityId;

    @Column(name = "venue_name", nullable = false, length = 150)
    private String venueName;

    @Column(name = "venue_address", nullable = false)
    private String venueAddress;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventStatus status;

    @Column(name = "first_sale_at", insertable = false, updatable = false)
    private Instant firstSaleAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Event() {
    }

    private Event(UUID id) {
        super(id);
    }

    public static Event createDraft(UUID id, UUID organizerId, String name, String normalizedName,
                                    String description, String imageKey, short categoryId, int cityId,
                                    String venueName, String venueAddress, Instant startsAt, Instant now) {
        Event event = new Event(id);
        event.organizerId = organizerId;
        event.name = name.trim();
        event.normalizedName = normalizedName;
        event.description = description;
        event.imageKey = imageKey;
        event.categoryId = categoryId;
        event.cityId = cityId;
        event.venueName = venueName.trim();
        event.venueAddress = venueAddress.trim();
        event.startsAt = startsAt;
        event.status = EventStatus.DRAFT;
        event.createdAt = now;
        event.updatedAt = now;
        return event;
    }

    public UUID getOrganizerId() { return organizerId; }
    public String getName() { return name; }
    public String getNormalizedName() { return normalizedName; }
    public String getDescription() { return description; }
    public String getImageKey() { return imageKey; }
    public short getCategoryId() { return categoryId; }
    public int getCityId() { return cityId; }
    public String getVenueName() { return venueName; }
    public String getVenueAddress() { return venueAddress; }
    public Instant getStartsAt() { return startsAt; }
    public EventStatus getStatus() { return status; }
    public Instant getFirstSaleAt() { return firstSaleAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}