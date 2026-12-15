package dev.obrenoxs.ticketing.catalog.internal.repository;

import dev.obrenoxs.ticketing.catalog.internal.domain.Event;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID> {

    Optional<Event> findByIdAndOrganizerId(UUID id, UUID organizerId);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update Event e set e.name = :name, e.normalizedName = :normalizedName,
            e.description = :description, e.imageKey = :imageKey,
            e.categoryId = :categoryId, e.cityId = :cityId,
            e.venueName = :venueName, e.venueAddress = :venueAddress,
            e.startsAt = :startsAt, e.updatedAt = :now
        where e.id = :id and e.organizerId = :organizerId
          and e.firstSaleAt is null
          and e.status <> dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus.CANCELED
        """)
    int updateAllIfNoSale(UUID id, UUID organizerId, String name, String normalizedName,
                          String description, String imageKey, short categoryId, int cityId,
                          String venueName, String venueAddress, Instant startsAt, Instant now);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update Event e set e.description = :description, e.imageKey = :imageKey, e.updatedAt = :now
        where e.id = :id and e.organizerId = :organizerId
          and e.status <> dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus.CANCELED
        """)
    int updateTextIfNotCanceled(UUID id, UUID organizerId, String description, String imageKey, Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Event> findForUpdateByIdAndOrganizerId(UUID id, UUID organizerId);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update Event e set e.status = dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus.PUBLISHED,
            e.updatedAt = :now
        where e.id = :id and e.organizerId = :organizerId
          and e.status = dev.obrenoxs.ticketing.catalog.internal.domain.EventStatus.DRAFT
        """)
    int publishIfDraft(UUID id, UUID organizerId, Instant now);
}
