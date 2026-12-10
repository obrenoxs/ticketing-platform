package dev.obrenoxs.ticketing.auth.internal.service;

import java.time.Instant;

public record IssuedRefreshToken(String value, Instant expiresAt) {}
