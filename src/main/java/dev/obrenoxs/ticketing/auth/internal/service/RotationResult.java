package dev.obrenoxs.ticketing.auth.internal.service;

import dev.obrenoxs.ticketing.auth.internal.security.AuthenticatedAccount;

public record RotationResult(AuthenticatedAccount account, IssuedRefreshToken refreshToken) {}
