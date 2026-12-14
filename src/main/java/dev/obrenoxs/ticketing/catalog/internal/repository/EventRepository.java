package dev.obrenoxs.ticketing.catalog.internal.repository;

import dev.obrenoxs.ticketing.catalog.internal.domain.Event;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID> {

    Optional<Event> findByIdAndOrganizerId(UUID id, UUID organizerId);
}
