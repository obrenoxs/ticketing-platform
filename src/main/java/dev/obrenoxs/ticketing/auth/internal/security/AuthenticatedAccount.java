package dev.obrenoxs.ticketing.auth.internal.security;

import dev.obrenoxs.ticketing.auth.internal.domain.Role;

import java.util.UUID;

public record AuthenticatedAccount(UUID accountId, Role role) {}
