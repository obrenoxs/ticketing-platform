package dev.obrenoxs.ticketing.auth.internal.dto;

import dev.obrenoxs.ticketing.auth.internal.domain.Role;

import java.util.UUID;

public record MeResponse(UUID accountId, Role role) {}
