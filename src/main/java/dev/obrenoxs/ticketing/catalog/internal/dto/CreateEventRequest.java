package dev.obrenoxs.ticketing.catalog.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record CreateEventRequest(
        @NotBlank @Size(max = 150) String name,
        @Size(max = 5000) String description,
        @Size(max = 255) String imageKey,
        @NotNull @Positive Short categoryId,
        @NotNull @Positive Integer cityId,
        @NotBlank @Size(max = 150) String venueName,
        @NotBlank @Size(max = 255) String venueAddress,
        @NotNull Instant startsAt) {}
