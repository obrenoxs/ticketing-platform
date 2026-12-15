package dev.obrenoxs.ticketing.catalog.internal.controller;

import dev.obrenoxs.ticketing.auth.api.CurrentAccount;
import dev.obrenoxs.ticketing.auth.api.CurrentAccountProvider;
import dev.obrenoxs.ticketing.catalog.internal.dto.EventRequest;
import dev.obrenoxs.ticketing.catalog.internal.dto.EventResponse;
import dev.obrenoxs.ticketing.catalog.internal.service.OrganizerEventService;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotencyKeyHeader;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentExecutor;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/organizer/events")
@PreAuthorize("hasRole('ORGANIZER')")
public class OrganizerEventController {

    private final OrganizerEventService service;
    private final IdempotentExecutor idempotent;
    private final CurrentAccountProvider currentAccount;

    public OrganizerEventController(OrganizerEventService service, IdempotentExecutor idempotent,
                                    CurrentAccountProvider currentAccount) {
        this.service = service;
        this.idempotent = idempotent;
        this.currentAccount = currentAccount;
    }

    @PostMapping
    public ResponseEntity<EventResponse> create(
            @RequestHeader(value = IdempotencyKeyHeader.NAME, required = false) String rawKey,
            @Valid @RequestBody EventRequest request) {
        CurrentAccount account = currentAccount.require();
        UUID key = IdempotencyKeyHeader.parse(rawKey);
        return idempotent.execute(account.id(), key, "CREATE_EVENT", request, 201,
                        EventResponse.class, () -> service.createDraft(account.id(), request))
                .toResponseEntity();
    }

    @PutMapping("/{eventId}")
    public EventResponse update(@PathVariable UUID eventId, @Valid @RequestBody EventRequest request) {
        return service.update(currentAccount.require().id(), eventId, request);
    }

    @PostMapping("/{eventId}/publish")
    public EventResponse publish(@PathVariable UUID eventId) {
        return service.publish(currentAccount.require().id(), eventId);
    }
}
