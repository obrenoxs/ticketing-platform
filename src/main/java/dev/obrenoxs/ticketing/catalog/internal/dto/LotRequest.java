package dev.obrenoxs.ticketing.catalog.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record LotRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull @Positive Integer priceCents,
        @NotNull @Positive Integer totalQuantity) {}
