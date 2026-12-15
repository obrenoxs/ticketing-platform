package dev.obrenoxs.ticketing.catalog.internal.repository;

import dev.obrenoxs.ticketing.catalog.internal.domain.Lot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LotRepository extends JpaRepository<Lot, UUID> {

    List<Lot> findByEventId(UUID eventId);
}
