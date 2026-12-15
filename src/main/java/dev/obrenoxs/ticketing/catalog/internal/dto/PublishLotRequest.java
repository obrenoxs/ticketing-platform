package dev.obrenoxs.ticketing.catalog.internal.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record PublishLotRequest(Instant salesStartAt, @NotNull Instant salesEndAt) {}
