package dev.obrenoxs.ticketing.catalog.internal.controller;

import dev.obrenoxs.ticketing.auth.api.CurrentAccount;
import dev.obrenoxs.ticketing.auth.api.CurrentAccountProvider;
import dev.obrenoxs.ticketing.catalog.internal.dto.LotRequest;
import dev.obrenoxs.ticketing.catalog.internal.dto.LotResponse;
import dev.obrenoxs.ticketing.catalog.internal.dto.PublishLotRequest;
import dev.obrenoxs.ticketing.catalog.internal.service.OrganizerLotService;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotencyKeyHeader;
import dev.obrenoxs.ticketing.platform.api.idempotency.IdempotentExecutor;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/organizer")
@PreAuthorize("hasRole('ORGANIZER')")
public class OrganizerLotController {

    private final OrganizerLotService service;
    private final IdempotentExecutor idempotent;
    private final CurrentAccountProvider currentAccount;

    public OrganizerLotController(OrganizerLotService service, IdempotentExecutor idempotent,
                                  CurrentAccountProvider currentAccount) {
        this.service = service;
        this.idempotent = idempotent;
        this.currentAccount = currentAccount;
    }

    @PostMapping("/events/{eventId}/lots")
    public ResponseEntity<LotResponse> create(
            @PathVariable UUID eventId,
            @RequestHeader(value = IdempotencyKeyHeader.NAME, required = false) String rawKey,
            @Valid @RequestBody LotRequest request) {
        CurrentAccount account = currentAccount.require();
        UUID key = IdempotencyKeyHeader.parse(rawKey);
        return idempotent.execute(account.id(), key, "CREATE_LOT:" + eventId, request, 201,
                        LotResponse.class, () -> service.createDraft(account.id(), eventId, request))
                .toResponseEntity();
    }

    @PutMapping("/lots/{lotId}")
    public LotResponse update(@PathVariable UUID lotId, @Valid @RequestBody LotRequest request) {
        return service.update(currentAccount.require().id(), lotId, request);
    }

    @PostMapping("/lots/{lotId}/publish")
    public LotResponse publish(@PathVariable UUID lotId, @Valid @RequestBody PublishLotRequest request) {
        return service.publish(currentAccount.require().id(), lotId, request);
    }
}
