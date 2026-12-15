package dev.obrenoxs.ticketing.catalog.internal.repository;

import dev.obrenoxs.ticketing.catalog.internal.domain.Lot;
import dev.obrenoxs.ticketing.catalog.internal.domain.LotStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface LotRepository extends JpaRepository<Lot, UUID> {

    List<Lot> findByEventId(UUID eventId);

    boolean existsByEventIdAndStatusNotAndSalesEndAtAfter(UUID eventId, LotStatus status, Instant instant);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update Lot l set l.name = :name, l.priceCents = :priceCents,
            l.totalQuantity = :totalQuantity, l.updatedAt = :now
        where l.id = :id
          and l.status = dev.obrenoxs.ticketing.catalog.internal.domain.LotStatus.DRAFT
        """)
    int updateDraft(UUID id, String name, int priceCents, int totalQuantity, Instant now);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update Lot l set l.totalQuantity = :totalQuantity, l.updatedAt = :now
        where l.id = :id
          and l.status = dev.obrenoxs.ticketing.catalog.internal.domain.LotStatus.PUBLISHED
          and l.totalQuantity <= :totalQuantity
        """)
    int increaseQuantityIfPublished(UUID id, int totalQuantity, Instant now);

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        update Lot l set l.status = dev.obrenoxs.ticketing.catalog.internal.domain.LotStatus.PUBLISHED,
            l.salesStartAt = :salesStartAt, l.salesEndAt = :salesEndAt, l.updatedAt = :now
        where l.id = :id
          and l.status = dev.obrenoxs.ticketing.catalog.internal.domain.LotStatus.DRAFT
        """)
    int publishIfDraft(UUID id, Instant salesStartAt, Instant salesEndAt, Instant now);

    boolean existsByEventIdAndStatusNot(UUID eventId, LotStatus status);
}
